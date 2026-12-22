package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.getcapacitor.JSObject
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the Android phone remembers about its own look and layout.
 *
 * Keys mirror GoodLayoutPrefs.swift so a layout exported by the iPhone can be
 * imported here and the same layout object can be sent back to the web shell.
 * The bottom bar is the visitor's own: up to four side tabs (two either side
 * of the fixed raised All screens button), changed from setup or from the All
 * screens grid.
 */
object GoodPrefs {
    private const val STORE = "goodpalantir.native"
    private const val TABS_KEY = "goodpalantir.native.tabs.v1"
    private const val SIDE_TABS_KEY = "goodpalantir.native.sideTabs.v1"
    private const val APP_ORDER_KEY = "goodpalantir.native.appOrder.v1"
    private const val HIDDEN_APPS_KEY = "goodpalantir.native.hiddenApps.v1"
    private const val CARDS_KEY = "goodpalantir.native.cards.v1"
    private const val HIDDEN_KEY = "goodpalantir.native.hiddenCards.v1"
    private const val THEME_KEY = "goodpalantir.native.theme.v1"
    private const val TEXT_SIZE_KEY = "goodpalantir.native.textSize.v1"
    private const val ACCENT_KEY = "goodpalantir.native.accent.v1"
    private const val SEEN_KEY = "goodpalantir.customize.seen.v1"

    const val DEFAULT_ACCENT = "#0A84FF"
    const val MAX_SIDE_TABS = 4

    /** The four side slots a new phone starts with, two either side of All. */
    val DEFAULT_SIDE_TABS = listOf("home", "maps", "news", "batman")
    private val ALL_TAB_IDS = listOf("home", "maps", "news", "crime", "batman", "thielbot", "ppn", "tools", "settings")
    private val ALL_CARDS = listOf(
        "threatSummary", "quickActions", "messages", "counts", "headlines", "earthquakes", "marketsEconomy",
    )

    var theme by mutableStateOf("dark")
        private set
    var accent by mutableStateOf(DEFAULT_ACCENT)
        private set
    var textSize by mutableStateOf("normal")
        private set
    var sideTabs by mutableStateOf(DEFAULT_SIDE_TABS)
        private set
    var appOrder by mutableStateOf(ALL_TAB_IDS)
        private set
    var hiddenApps by mutableStateOf(emptySet<String>())
        private set
    var cards by mutableStateOf(ALL_CARDS)
        private set
    var hiddenCards by mutableStateOf(emptySet<String>())
        private set
    var customizeSeen by mutableStateOf(false)
        private set

    private var prefs: SharedPreferences? = null
    var onLayoutChanged: (() -> Unit)? = null

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        prefs = store
        theme = if (store.getString(THEME_KEY, "dark") == "light") "light" else "dark"
        textSize = store.getString(TEXT_SIZE_KEY, "normal")?.takeIf { it in listOf("small", "normal", "large") } ?: "normal"
        accent = normalizeAccent(store.getString(ACCENT_KEY, DEFAULT_ACCENT))
        customizeSeen = store.getBoolean(SEEN_KEY, false)
        appOrder = sanitizeAppOrder(parseStringList(store.getString(APP_ORDER_KEY, null)))
        hiddenApps = sanitizeHiddenApps(parseStringList(store.getString(HIDDEN_APPS_KEY, null))?.toSet() ?: emptySet(), appOrder)
        // Older builds saved the bar in tabs.v1; iPhone layouts call it sideTabs.
        val storedSide = parseStringList(store.getString(SIDE_TABS_KEY, null))
            ?: parseStringList(store.getString(TABS_KEY, null))
        sideTabs = sanitizeSideTabs(storedSide)
        cards = sanitizeCards(parseStringList(store.getString(CARDS_KEY, null)) ?: ALL_CARDS)
        hiddenCards = sanitizeHidden(parseStringList(store.getString(HIDDEN_KEY, null))?.toSet() ?: emptySet(), cards)
    }

    fun normalizeAccent(value: String?): String {
        val text = value?.trim()?.uppercase() ?: return DEFAULT_ACCENT
        return if (Regex("^#[0-9A-F]{6}$").matches(text)) text else DEFAULT_ACCENT
    }

    /** Old installs called PPN "bulletin"; the door is the same one. */
    private fun migrate(id: String): String = if (id == "bulletin") "ppn" else id

    private fun parseStringList(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { value -> value.isNotBlank() } }
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeSideTabs(raw: List<String>?): List<String> {
        if (raw == null) return DEFAULT_SIDE_TABS
        val picked = mutableListOf<String>()
        for (rawId in raw) {
            val id = migrate(rawId)
            if (id in ALL_TAB_IDS && id !in picked) {
                picked.add(id)
                if (picked.size >= MAX_SIDE_TABS) break
            }
        }
        return if (picked.isEmpty()) DEFAULT_SIDE_TABS else picked
    }

    private fun sanitizeAppOrder(raw: List<String>?): List<String> {
        val out = mutableListOf<String>()
        if (raw != null) {
            for (rawId in raw) {
                val id = migrate(rawId)
                if (id in ALL_TAB_IDS && id !in out) out.add(id)
            }
        }
        for (id in ALL_TAB_IDS) if (id !in out) out.add(id)
        return out
    }

    private fun sanitizeHiddenApps(raw: Set<String>, order: List<String>): Set<String> {
        val hidden = raw.map { migrate(it) }.filter { it in order }.toMutableSet()
        if (hidden.size >= order.size && order.isNotEmpty()) hidden.remove(order.first())
        return hidden
    }

    private fun sanitizeCards(raw: List<String>): List<String> {
        val out = mutableListOf<String>()
        for (id in raw) if (id in ALL_CARDS && id !in out) out.add(id)
        for (id in ALL_CARDS) if (id !in out) out.add(id)
        return out
    }

    private fun sanitizeHidden(raw: Set<String>, cards: List<String>): Set<String> {
        val hidden = raw.intersect(ALL_CARDS.toSet()).toMutableSet()
        if (hidden.size >= cards.size && cards.isNotEmpty()) hidden.remove(cards.first())
        return hidden
    }

    private fun save() {
        val store = prefs ?: return
        store.edit()
            .putString(TABS_KEY, JSONArray(sideTabs).toString())
            .putString(SIDE_TABS_KEY, JSONArray(sideTabs).toString())
            .putString(APP_ORDER_KEY, JSONArray(appOrder).toString())
            .putString(HIDDEN_APPS_KEY, JSONArray(hiddenApps.toList()).toString())
            .putString(CARDS_KEY, JSONArray(cards).toString())
            .putString(HIDDEN_KEY, JSONArray(hiddenCards.toList()).toString())
            .putString(THEME_KEY, theme)
            .putString(TEXT_SIZE_KEY, textSize)
            .putString(ACCENT_KEY, accent)
            .putBoolean(SEEN_KEY, customizeSeen)
            .apply()
    }

    fun setTheme(next: String, notify: Boolean = true) {
        val value = if (next == "light") "light" else "dark"
        if (value == theme) return
        theme = value
        save()
        if (notify) onLayoutChanged?.invoke()
    }

    fun toggleTheme(): String {
        val next = if (theme == "dark") "light" else "dark"
        setTheme(next)
        return next
    }

    fun setTextSize(next: String, notify: Boolean = true) {
        val value = if (next in listOf("small", "normal", "large")) next else "normal"
        if (value == textSize) return
        textSize = value
        save()
        if (notify) onLayoutChanged?.invoke()
    }

    fun setAccent(next: String?, notify: Boolean = true) {
        val value = normalizeAccent(next)
        if (value == accent) return
        accent = value
        save()
        if (notify) onLayoutChanged?.invoke()
    }

    fun markCustomizeSeen(seen: Boolean) {
        customizeSeen = seen
        save()
    }

    fun exportLayout(): JSObject {
        return JSObject()
            .put("tabs", JSONArray(sideTabs))
            .put("sideTabs", JSONArray(sideTabs))
            .put("appOrder", JSONArray(appOrder))
            .put("hiddenApps", JSONArray(hiddenApps.toList()))
            .put("cards", JSONArray(cards))
            .put("hiddenCards", JSONArray(hiddenCards.toList()))
            .put("theme", theme)
            .put("textSize", textSize)
            .put("accent", accent)
    }

    fun applyLayout(raw: JSONObject?): Boolean {
        if (raw == null) return false
        var changed = false
        fun listOfArray(arr: JSONArray?): List<String>? {
            if (arr == null) return null
            return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { v -> v.isNotBlank() } }
        }
        val incomingSide = listOfArray(raw.optJSONArray("sideTabs")) ?: listOfArray(raw.optJSONArray("tabs"))
        if (incomingSide != null) {
            val next = sanitizeSideTabs(incomingSide)
            if (next != sideTabs) {
                sideTabs = next
                changed = true
            }
        }
        raw.optJSONArray("appOrder")?.let { arr ->
            val next = sanitizeAppOrder(listOfArray(arr))
            if (next != appOrder) {
                appOrder = next
                hiddenApps = sanitizeHiddenApps(hiddenApps, next)
                changed = true
            }
        }
        raw.optJSONArray("hiddenApps")?.let { arr ->
            val incoming = (listOfArray(arr) ?: emptyList()).toSet()
            val next = sanitizeHiddenApps(incoming, appOrder)
            if (next != hiddenApps) {
                hiddenApps = next
                changed = true
            }
        }
        raw.optJSONArray("cards")?.let { arr ->
            val next = sanitizeCards(listOfArray(arr) ?: emptyList())
            if (next != cards) {
                cards = next
                changed = true
            }
        }
        raw.optJSONArray("hiddenCards")?.let { arr ->
            val incoming = (listOfArray(arr) ?: emptyList()).toSet()
            val next = sanitizeHidden(incoming, cards)
            if (next != hiddenCards) {
                hiddenCards = next
                changed = true
            }
        }
        raw.optString("theme").takeIf { it.isNotBlank() }?.let { value ->
            val next = if (value == "light") "light" else "dark"
            if (next != theme) {
                theme = next
                changed = true
            }
        }
        raw.optString("textSize").takeIf { it in listOf("small", "normal", "large") }?.let { value ->
            if (value != textSize) {
                textSize = value
                changed = true
            }
        }
        raw.optString("accent").takeIf { it.isNotBlank() }?.let { value ->
            val next = normalizeAccent(value)
            if (next != accent) {
                accent = next
                changed = true
            }
        }
        if (changed) save()
        return changed
    }

    /** The side slots in order, up to four, two either side of the All button. */
    fun sideTabDefinitions(): List<GoodTabDefinition> =
        sideTabs.mapNotNull { id -> GoodTabs.firstOrNull { it.id == id } }

    /** Every app in the All screens grid order. */
    fun appDefinitions(): List<GoodTabDefinition> =
        appOrder.mapNotNull { id -> GoodTabs.firstOrNull { it.id == id } }

    fun visibleAppDefinitions(): List<GoodTabDefinition> =
        appDefinitions().filter { it.id !in hiddenApps }

    fun hiddenAppDefinitions(): List<GoodTabDefinition> =
        appDefinitions().filter { it.id in hiddenApps }

    fun visibleCards(): List<String> = cards.filter { it !in hiddenCards }

    /**
     * Put a tab on the bottom bar or take it off. The bar holds four side
     * tabs, two either side of the raised All button.
     */
    fun toggleSideTab(id: String) {
        if (id !in ALL_TAB_IDS) return
        val picked = sideTabs.toMutableList()
        if (id in picked) {
            picked.remove(id)
            if (picked.isEmpty()) picked.add(DEFAULT_SIDE_TABS.first())
        } else if (picked.size < MAX_SIDE_TABS) {
            picked.add(id)
        } else {
            return
        }
        sideTabs = picked
        save()
        onLayoutChanged?.invoke()
    }

    fun toggleHiddenApp(id: String) {
        if (id !in ALL_TAB_IDS) return
        val next = hiddenApps.toMutableSet()
        if (id in next) {
            next.remove(id)
        } else {
            val visible = appOrder.count { it !in next }
            if (visible <= 1) return
            next.add(id)
        }
        hiddenApps = next
        save()
        onLayoutChanged?.invoke()
    }

    /** Move an app one place earlier or later in the All screens grid. */
    fun moveApp(id: String, delta: Int) {
        val order = appOrder.toMutableList()
        val index = order.indexOf(id)
        if (index < 0) return
        val target = index + delta
        if (target < 0 || target >= order.size) return
        order.removeAt(index)
        order.add(target, id)
        appOrder = order
        save()
        onLayoutChanged?.invoke()
    }

    fun setCardHidden(id: String, hidden: Boolean) {
        if (id !in ALL_CARDS) return
        if (hidden) {
            val visible = visibleCards()
            if (visible.size <= 1 && id in visible) return
            hiddenCards = hiddenCards + id
        } else {
            hiddenCards = hiddenCards - id
        }
        save()
        onLayoutChanged?.invoke()
    }

    fun resetCards() {
        cards = ALL_CARDS
        hiddenCards = emptySet()
        save()
        onLayoutChanged?.invoke()
    }

    /** Back to the four default side tabs. */
    fun resetTabs() {
        sideTabs = DEFAULT_SIDE_TABS
        save()
        onLayoutChanged?.invoke()
    }

    /** Back to the default grid: every app, in the default order. */
    fun resetApps() {
        appOrder = ALL_TAB_IDS
        hiddenApps = emptySet()
        save()
        onLayoutChanged?.invoke()
    }
}

data class GoodTabDefinition(
    val id: String,
    val title: String,
    val symbol: String,
    val path: String,
    val barTitle: String = title,
)

val GoodTabs = listOf(
    GoodTabDefinition("home", "Home", "⌂", "/dashboard"),
    GoodTabDefinition("maps", "Maps", "◎", "/maps"),
    GoodTabDefinition("news", "News", "▤", "/news"),
    GoodTabDefinition("crime", "Crime Data", "▥", "/crime"),
    GoodTabDefinition("batman", "Batman Mode", "◆", "/batman/investigate"),
    GoodTabDefinition("thielbot", "ThielBot", "✦", "/thielbot"),
    GoodTabDefinition("ppn", "PPN", "▦", "/ppn"),
    GoodTabDefinition("tools", "Tools/Resources", "⚒", "/tools", barTitle = "Tools"),
    GoodTabDefinition("settings", "Settings", "⚙", "/settings"),
)
