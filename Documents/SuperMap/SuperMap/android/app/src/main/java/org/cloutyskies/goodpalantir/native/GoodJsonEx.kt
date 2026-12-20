package org.cloutyskies.goodpalantir.native

import org.json.JSONArray
import org.json.JSONObject

/** Short readers the native screens use so payload parsing stays compact. */
fun JSONArray?.rows(): List<JSONObject> = this?.objects() ?: emptyList()

fun JSONArray?.strs(): List<String> = this?.texts() ?: emptyList()

fun JSONObject?.str(key: String, fallback: String = ""): String = jsonText(this, key, fallback)

fun JSONObject?.num(key: String): Double = jsonDouble(this, key) ?: 0.0

fun JSONObject?.numOrNull(key: String): Double? = jsonDouble(this, key)

fun JSONObject?.flag(key: String, fallback: Boolean = false): Boolean = jsonBool(this, key, fallback)

fun JSONObject?.obj(key: String): JSONObject? = jsonObject(this, key)

fun JSONObject?.rows(key: String): List<JSONObject> = jsonArray(this, key).rows()

fun JSONObject?.strs(key: String): List<String> = jsonArray(this, key).strs()

/** "12m ago" style labels shared by the social screens. */
fun goodWhen(ms: Long): String {
    if (ms <= 0L) return ""
    val diff = System.currentTimeMillis() - ms
    if (diff < 60_000L) return "now"
    val minutes = diff / 60_000L
    if (minutes < 60) return "${minutes}m ago"
    val hours = minutes / 60
    if (hours < 24) return "${hours}h ago"
    val days = hours / 24
    if (days < 7) return "${days}d ago"
    val weeks = days / 7
    if (weeks < 5) return "${weeks}w ago"
    return java.text.SimpleDateFormat("MMM d", java.util.Locale.US).format(java.util.Date(ms))
}

fun goodShortTime(ms: Long): String {
    if (ms <= 0L) return ""
    return java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US).format(java.util.Date(ms))
}
