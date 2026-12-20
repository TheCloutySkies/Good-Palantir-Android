package org.cloutyskies.goodpalantir.native

import android.os.Handler
import android.os.Looper
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sends native screen actions back to the matching React host component.
 *
 * The JS side registers `GoodPhone.addListener("<screen>Action", ...)`; the
 * event name and action shape match GoodPhonePlugin.swift exactly.
 */
object GoodPhoneEvents {
    private val main = Handler(Looper.getMainLooper())
    private var phone: GoodPhonePlugin? = null

    fun bind(plugin: GoodPhonePlugin) {
        phone = plugin
    }

    fun send(event: String, action: JSONObject) {
        val plugin = phone ?: return
        try {
            val data = JSObject.fromJSONObject(action)
            main.post { plugin.sendToWeb(event, data) }
        } catch (_: Exception) {
            // A malformed action is not worth crashing the screen for.
        }
    }

    fun phoneAction(event: String, action: JSONObject) = send(event, action)
}

@CapacitorPlugin(name = "GoodPhone")
class GoodPhonePlugin : Plugin() {
    override fun load() {
        val context = getContext()
        GoodPrefs.init(context)
        OfflineStore.init(context)
        GoodNotifications.ensureChannels(context)
        GoodWork.schedule(context)
        GoodPhoneEvents.bind(this)
        GoodRoutes.bind(this)
        GoodShareTarget.bind(this)
        GoodPrefs.onLayoutChanged = {
            NativeScreenHost.runOnUi {
                sendToWeb("layoutAction", JSObject().put("layout", GoodPrefs.exportLayout()))
            }
        }
    }

    fun sendToWeb(event: String, data: JSObject) {
        notifyListeners(event, data)
    }

    private fun closeTools() {
        GoodPhoneEvents.send("toolsAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("tools")
    }

    private fun closeHandover() {
        GoodPhoneEvents.send("handoverAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("handover")
    }

    private fun closeSearch() {
        GoodPhoneEvents.send("searchAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("search")
    }

    private fun closeNews() {
        GoodPhoneEvents.send("newsAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("news")
    }

    private fun closeSettings() {
        GoodPhoneEvents.send("accountAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("settings")
    }

    private fun closeCrime() {
        GoodPhoneEvents.send("crimeAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("crime")
    }

    private fun closeMessenger() {
        GoodPhoneEvents.send("messengerAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("messenger")
    }

    private fun backMessenger() {
        if (jsonText(MessengerStore.raw, "activeId").isNotBlank()) {
            GoodPhoneEvents.send("messengerAction", JSONObject().put("type", "back"))
        } else {
            closeMessenger()
        }
    }

    private fun closeThielBot() {
        val returnPath = ThielBotUi.returnPath
        GoodPhoneEvents.send(
            "thielbotAction",
            JSONObject().put("type", "close").put("returnPath", returnPath),
        )
        NativeScreenHost.dismiss("thielbot")
    }

    @PluginMethod
    fun presentHome(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        NativeScreenHost.runOnUi {
            HomeStore.data = parseHomeData(raw)
            NativeScreenHost.present(
                key = "home",
                overlay = false,
                onBack = { NativeScreenHost.minimize() },
            ) {
                HomeScreen { action -> GoodPhoneEvents.send("homeAction", action) }
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateHome(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) {
            NativeScreenHost.runOnUi { HomeStore.data = parseHomeData(raw) }
        }
        call.resolve()
    }

    @PluginMethod
    fun dismissHome(call: PluginCall) {
        NativeScreenHost.dismiss("home")
        call.resolve()
    }

    @PluginMethod
    fun presentTools(call: PluginCall) {
        val tools = call.getArray("tools") as? JSONArray
        val sections = call.getArray("sections") as? JSONArray
        NativeScreenHost.runOnUi {
            ToolsStore.data = parseToolsData(tools, sections)
            NativeScreenHost.present(
                key = "tools",
                overlay = false,
                onBack = { closeTools() },
            ) {
                ToolsScreen(
                    onAction = { action -> GoodPhoneEvents.send("toolsAction", action) },
                    onClose = { closeTools() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateTools(call: PluginCall) {
        val tools = call.getArray("tools") as? JSONArray
        val sections = call.getArray("sections") as? JSONArray
        if (tools != null || sections != null) {
            NativeScreenHost.runOnUi {
                val old = ToolsStore.data
                ToolsStore.data = if (tools != null && sections != null) {
                    parseToolsData(tools, sections)
                } else {
                    // Rare partial update: keep the side that was not sent.
                    val mergedTools = tools ?: JSONArray()
                    val mergedSections = sections ?: JSONArray()
                    if (tools != null) parseToolsData(mergedTools, JSONArray()).copy(sections = old.sections)
                    else parseToolsData(JSONArray(), mergedSections).copy(tools = old.tools)
                }
            }
        }
        call.resolve()
    }

    @PluginMethod
    fun dismissTools(call: PluginCall) {
        NativeScreenHost.dismiss("tools")
        call.resolve()
    }

    @PluginMethod
    fun presentHandover(call: PluginCall) {
        val title = call.getString("title") ?: "HANDOVER.MD"
        val text = call.getString("text") ?: ""
        val blocks = call.getArray("blocks") as? JSONArray
        NativeScreenHost.runOnUi {
            HandoverStore.title = title
            HandoverStore.text = text
            HandoverStore.blocks = parseHandoverBlocks(blocks)
            NativeScreenHost.present(
                key = "handover",
                overlay = false,
                onBack = { closeHandover() },
            ) {
                HandoverScreen(onClose = { closeHandover() })
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun dismissHandover(call: PluginCall) {
        NativeScreenHost.dismiss("handover")
        call.resolve()
    }

    @PluginMethod
    fun presentBrowser(call: PluginCall) {
        val url = call.getString("url") ?: ""
        if (url.startsWith("http://") || url.startsWith("https://")) {
            NativeScreenHost.runOnUi {
                openExternal(getContext(), url)
                call.resolve()
            }
        } else {
            call.reject("That link is not usable.")
        }
    }

    @PluginMethod
    fun getPrefs(call: PluginCall) {
        call.resolve(GoodPrefs.exportLayout())
    }

    @PluginMethod
    fun setTheme(call: PluginCall) {
        val theme = call.getString("theme") ?: "dark"
        NativeScreenHost.runOnUi {
            GoodPrefs.setTheme(theme)
            call.resolve()
        }
    }

    @PluginMethod
    fun setTextSize(call: PluginCall) {
        val size = call.getString("textSize") ?: "normal"
        NativeScreenHost.runOnUi {
            GoodPrefs.setTextSize(size)
            call.resolve()
        }
    }

    @PluginMethod
    fun applyLayout(call: PluginCall) {
        val raw = call.getObject("layout") as? JSONObject
        NativeScreenHost.runOnUi {
            GoodPrefs.applyLayout(raw)
            call.resolve(JSObject().put("layout", GoodPrefs.exportLayout()))
        }
    }

    @PluginMethod
    fun setAccent(call: PluginCall) {
        val accent = call.getString("accent")
        NativeScreenHost.runOnUi {
            GoodPrefs.setAccent(accent)
            call.resolve(JSObject().put("accent", GoodPrefs.accent))
        }
    }

    @PluginMethod
    fun setCustomizeSeen(call: PluginCall) {
        val seen = call.getBoolean("seen") ?: true
        NativeScreenHost.runOnUi {
            GoodPrefs.markCustomizeSeen(seen)
            if (!seen) GoodFirstRun.show()
            call.resolve()
        }
    }

    @PluginMethod
    fun routeReady(call: PluginCall) {
        GoodRoutes.ready(this)
        call.resolve()
    }

    @PluginMethod
    fun setRecentCases(call: PluginCall) {
        val cases = call.getArray("cases") as? JSONArray ?: JSONArray()
        NativeScreenHost.runOnUi { GoodRoutes.setRecentCases(getContext(), cases) }
        call.resolve()
    }

    @PluginMethod
    fun presentSearch(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        NativeScreenHost.runOnUi {
            applySearch(raw)
            NativeScreenHost.present(
                key = "search",
                overlay = false,
                onBack = { closeSearch() },
            ) {
                SearchScreen(
                    onAction = { action -> GoodPhoneEvents.send("searchAction", action) },
                    onClose = { closeSearch() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateSearch(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { applySearch(raw) }
        call.resolve()
    }

    private fun applySearch(raw: JSONObject?) {
        val parsed = parseSearchData(raw)
        SearchStore.query = parsed.query
        SearchStore.sections = parsed.sections
        SearchStore.records = parsed.records
        SearchStore.places = parsed.places
        SearchStore.state = parsed.state
    }

    @PluginMethod
    fun dismissSearch(call: PluginCall) {
        NativeScreenHost.dismiss("search")
        call.resolve()
    }

    @PluginMethod
    fun presentNews(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject ?: JSONObject()
        NativeScreenHost.runOnUi {
            NewsStore.raw = raw
            NativeScreenHost.present(
                key = "news",
                overlay = false,
                onBack = { closeNews() },
            ) {
                NewsScreen(
                    onAction = { action -> GoodPhoneEvents.send("newsAction", action) },
                    onClose = { closeNews() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateNews(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { NewsStore.raw = raw }
        call.resolve()
    }

    @PluginMethod
    fun dismissNews(call: PluginCall) {
        NativeScreenHost.dismiss("news")
        call.resolve()
    }

    @PluginMethod
    fun presentSettings(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject ?: JSONObject()
        NativeScreenHost.runOnUi {
            AccountStore.raw = raw
            AccountUi.error = ""
            AccountUi.message = ""
            NativeScreenHost.present(
                key = "settings",
                overlay = false,
                onBack = { closeSettings() },
            ) {
                AccountScreen(
                    onAction = { action -> GoodPhoneEvents.send("accountAction", action) },
                    onClose = { closeSettings() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateSettings(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) {
            NativeScreenHost.runOnUi {
                AccountStore.raw = raw
                if (!jsonBool(raw, "signedIn", false)) AccountUi.unlockedUid = null
            }
        }
        call.resolve()
    }

    @PluginMethod
    fun dismissSettings(call: PluginCall) {
        NativeScreenHost.dismiss("settings")
        call.resolve()
    }

    @PluginMethod
    fun settingsResult(call: PluginCall) {
        val ok = call.getBoolean("ok") ?: false
        val error = call.getString("error") ?: ""
        val message = call.getString("message") ?: ""
        NativeScreenHost.runOnUi {
            AccountUi.error = if (ok) "" else error
            AccountUi.message = if (ok) message else ""
        }
        call.resolve()
    }

    @PluginMethod
    fun presentCrime(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject ?: JSONObject()
        NativeScreenHost.runOnUi {
            CrimeStore.raw = raw
            NativeScreenHost.present(
                key = "crime",
                overlay = false,
                onBack = { closeCrime() },
            ) {
                CrimeScreen(
                    onAction = { action -> GoodPhoneEvents.send("crimeAction", action) },
                    onClose = { closeCrime() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateCrime(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { CrimeStore.raw = raw }
        call.resolve()
    }

    @PluginMethod
    fun dismissCrime(call: PluginCall) {
        NativeScreenHost.dismiss("crime")
        call.resolve()
    }

    @PluginMethod
    fun presentMessenger(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject ?: JSONObject()
        NativeScreenHost.runOnUi {
            MessengerStore.raw = raw
            NativeScreenHost.present(
                key = "messenger",
                overlay = true,
                onBack = { backMessenger() },
            ) {
                MessengerScreen(
                    onAction = { action -> GoodPhoneEvents.send("messengerAction", action) },
                    onClose = { closeMessenger() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateMessenger(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { MessengerStore.raw = raw }
        call.resolve()
    }

    @PluginMethod
    fun dismissMessenger(call: PluginCall) {
        NativeScreenHost.dismiss("messenger")
        call.resolve()
    }

    @PluginMethod
    fun presentThielBot(call: PluginCall) {
        val apiBase = call.getString("apiBase") ?: "https://supermap-api.onrender.com"
        val returnPath = call.getString("returnPath") ?: ""
        val initialQuestion = call.getString("initialQuestion") ?: ""
        val client = call.getObject("client") as? JSONObject
        OfflineStore.setApiBase(getContext(), apiBase)
        NativeScreenHost.runOnUi {
            ThielBotUi.apiBase = apiBase
            ThielBotUi.client = client
            ThielBotUi.returnPath = returnPath
            ThielBotUi.initialQuestion = initialQuestion
            ThielBotUi.pending = false
            ThielBotUi.error = ""
            ThielBotUi.phase = ""
            if (ThielBotUi.turns.isNotEmpty() && initialQuestion.isBlank()) ThielBotUi.turns.clear()
            NativeScreenHost.present(
                key = "thielbot",
                overlay = true,
                onBack = { closeThielBot() },
            ) {
                ThielBotScreen(onClose = { closeThielBot() })
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun dismissThielBot(call: PluginCall) {
        NativeScreenHost.dismiss("thielbot")
        call.resolve()
    }

    @PluginMethod
    fun updateThielBotContext(call: PluginCall) {
        val client = call.getObject("client") as? JSONObject
        if (client != null) NativeScreenHost.runOnUi { ThielBotUi.client = client }
        call.resolve()
    }

    @PluginMethod
    fun presentMaps(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        NativeScreenHost.runOnUi {
            MapsStore.data = parseMapsData(raw)
            NativeScreenHost.present(
                key = "maps",
                overlay = false,
                onBack = { closeMaps() },
            ) {
                MapsScreen(
                    onAction = { action -> GoodPhoneEvents.send("mapsAction", action) },
                    onClose = { closeMaps() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateMaps(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { MapsStore.data = parseMapsData(raw) }
        call.resolve()
    }

    @PluginMethod
    fun updateMapsWebcams(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { MapsStore.data = applyMapsWebcams(MapsStore.data, raw) }
        call.resolve()
    }

    @PluginMethod
    fun updateMapsAircraft(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { MapsStore.data = applyMapsAircraft(MapsStore.data, raw) }
        call.resolve()
    }

    @PluginMethod
    fun dismissMaps(call: PluginCall) {
        NativeScreenHost.dismiss("maps")
        call.resolve()
    }

    private fun closeMaps() {
        GoodPhoneEvents.send("mapsAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("maps")
    }

    // The remaining methods are registered now so JS host components written
    // for the later phases can call them safely while their Compose screens
    // are still on the web fallback.
    @PluginMethod
    fun presentBulletin(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject ?: JSONObject()
        NativeScreenHost.runOnUi {
            BulletinStore.raw = raw
            NativeScreenHost.present(
                key = "bulletin",
                overlay = false,
                onBack = { backBulletin() },
            ) {
                BulletinScreen(
                    onAction = { action -> GoodPhoneEvents.send("bulletinAction", action) },
                    onClose = { closeBulletin() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun updateBulletin(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject
        if (raw != null) NativeScreenHost.runOnUi { BulletinStore.raw = raw }
        call.resolve()
    }

    @PluginMethod
    fun dismissBulletin(call: PluginCall) {
        NativeScreenHost.dismiss("bulletin")
        call.resolve()
    }

    private fun closeBulletin() {
        GoodPhoneEvents.send("bulletinAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("bulletin")
    }

    private fun backBulletin() {
        val raw = BulletinStore.raw
        when {
            raw.obj("profile") != null ->
                GoodPhoneEvents.send("bulletinAction", JSONObject().put("type", "closeProfile"))
            jsonText(raw, "bulletinId").isNotBlank() ->
                GoodPhoneEvents.send("bulletinAction", JSONObject().put("type", "openBulletin").put("bulletinId", ""))
            jsonText(raw, "threadId").isNotBlank() ->
                GoodPhoneEvents.send("bulletinAction", JSONObject().put("type", "selectThread").put("threadId", ""))
            jsonText(raw, "albumId").isNotBlank() ->
                GoodPhoneEvents.send("bulletinAction", JSONObject().put("type", "openAlbum").put("albumId", ""))
            jsonText(raw, "boardId").isNotBlank() ->
                GoodPhoneEvents.send("bulletinAction", JSONObject().put("type", "selectBoard").put("boardId", ""))
            else -> closeBulletin()
        }
    }

    @PluginMethod
    fun presentForensics(call: PluginCall) {
        val raw = call.getObject("data") as? JSONObject ?: JSONObject()
        NativeScreenHost.runOnUi {
            ForensicsStore.raw = raw
            NativeScreenHost.present(
                key = "forensics",
                overlay = false,
                onBack = { closeForensics() },
            ) {
                ForensicsScreen(
                    onAction = { action -> GoodPhoneEvents.send("forensicsAction", action) },
                    onClose = { closeForensics() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun dismissForensics(call: PluginCall) {
        NativeScreenHost.dismiss("forensics")
        call.resolve()
    }

    private fun closeForensics() {
        GoodPhoneEvents.send("forensicsAction", JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("forensics")
    }

    private fun offlineResult(call: PluginCall) {
        val payload = OfflineStore.offlinePayload(getContext())
        call.resolve(JSObject.fromJSONObject(payload))
    }

    @PluginMethod
    fun getOfflineState(call: PluginCall) {
        NativeScreenHost.runOnUi { offlineResult(call) }
    }

    @PluginMethod
    fun refreshOffline(call: PluginCall) {
        if (OfflineStore.busy) {
            NativeScreenHost.runOnUi { offlineResult(call) }
            return
        }
        Thread {
            OfflineStore.init(getContext())
            OfflineStore.refreshAll(getContext(), notify = true)
            NativeScreenHost.runOnUi { offlineResult(call) }
        }.start()
    }

    @PluginMethod
    fun setMyArea(call: PluginCall) {
        val lat = call.getDouble("lat") ?: 0.0
        val lon = call.getDouble("lon") ?: 0.0
        val radius = call.getDouble("radiusMiles") ?: 25.0
        val name = call.getString("name") ?: "My area"
        NativeScreenHost.runOnUi {
            OfflineStore.init(getContext())
            OfflineStore.setMyArea(getContext(), name, lat, lon, radius)
            offlineResult(call)
        }
        Thread {
            if (OfflineStore.myArea != null) {
                OfflineStore.refreshLocalAlerts(getContext(), notify = true)
            }
        }.start()
    }
}
