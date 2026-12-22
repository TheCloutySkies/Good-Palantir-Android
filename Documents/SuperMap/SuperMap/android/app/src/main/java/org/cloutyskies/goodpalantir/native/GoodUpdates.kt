package org.cloutyskies.goodpalantir.native

import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Self update for the sideloaded APK.
 *
 * Android's Play in-app update only exists for Play installs, so the app reads
 * the latest GitHub release instead: on launch at most once a day on Wi-Fi, or
 * any time from Settings. A newer release shows a card with its notes;
 * Download fetches the APK with DownloadManager and posts a notification whose
 * tap opens the system installer.
 */
object GoodUpdates {
    const val REPO = "TheCloutySkies/Good-Palantir-Android"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val STORE = "goodpalantir.updates"
    private const val KEY_CHECKED = "checkedAt"
    private const val KEY_DISMISSED = "dismissedVersion"
    private const val KEY_DOWNLOAD_ID = "downloadId"
    private const val KEY_DOWNLOAD_VERSION = "downloadVersion"
    private const val CHECK_EVERY_MS = 24L * 60 * 60 * 1000
    private const val CHANNEL = "goodpalantir.updates"
    private const val NOTIFICATION_ID = 4401

    data class Release(
        val version: String,
        val tag: String,
        val notes: String,
        val apkUrl: String,
        val sizeBytes: Long,
    )

    var available by mutableStateOf<Release?>(null)
        private set
    var downloading by mutableStateOf(false)
        private set
    var downloadedVersion by mutableStateOf("")
        private set
    var message by mutableStateOf("")
        private set
    var checkedAt by mutableStateOf(0L)
        private set
    var dismissedVersion by mutableStateOf("")
        private set

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var receiver: BroadcastReceiver? = null

    fun currentVersion(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "0"
        } catch (_: Exception) {
            "0"
        }
    }

    private fun parts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V").substringBefore('-')
            .split('.').mapNotNull { it.trim().toIntOrNull() }

    /** True when [latest] is a later version than [current] (v0.5 is later than v0.4). */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until max(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun isWifi(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = manager.activeNetwork ?: return false
            val caps = manager.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    /** Reads the saved state and checks at most once a day, on Wi-Fi only. */
    fun onLaunch(context: Context) {
        val store = prefs(context)
        checkedAt = store.getLong(KEY_CHECKED, 0L)
        dismissedVersion = store.getString(KEY_DISMISSED, "") ?: ""
        downloadedVersion = store.getString(KEY_DOWNLOAD_VERSION, "") ?: ""
        if (System.currentTimeMillis() - checkedAt < CHECK_EVERY_MS) return
        if (!isWifi(context)) return
        check(context, force = false)
    }

    private fun fetchLatest(): Release? {
        val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "GoodPalantir-Android")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            if (tag.isBlank()) return null
            val version = tag.removePrefix("v").removePrefix("V")
            var apkUrl = ""
            var size = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith("-android.apk") && !name.contains("-wear")) {
                        apkUrl = asset.optString("browser_download_url")
                        size = asset.optLong("size")
                        break
                    }
                }
            }
            if (apkUrl.isBlank()) return null
            return Release(version, tag, json.optString("body").trim(), apkUrl, size)
        } catch (_: Exception) {
            return null
        } finally {
            conn.disconnect()
        }
    }

    /** Asks GitHub for the latest release; force ignores the once-a-day and Wi-Fi gates. */
    fun check(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        if (force) message = "Checking for updates…"
        executor.execute {
            val release = fetchLatest()
            main.post {
                checkedAt = System.currentTimeMillis()
                prefs(app).edit().putLong(KEY_CHECKED, checkedAt).apply()
                val current = currentVersion(app)
                when {
                    release == null -> if (force) message = "Could not check for updates. Try again in a moment."
                    isNewer(release.version, current) -> {
                        available = release
                        message = ""
                    }
                    else -> {
                        available = null
                        message = "You're on the latest version (v$current)."
                    }
                }
            }
        }
    }

    fun dismiss(context: Context) {
        val release = available ?: return
        dismissedVersion = release.version
        prefs(context).edit().putString(KEY_DISMISSED, release.version).apply()
        available = null
    }

    private fun fileName(version: String): String = "good-palantir-$version-android.apk"

    fun download(context: Context) {
        val release = available ?: return
        if (downloading) return
        try {
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("Good Palantir ${release.version}")
                .setDescription("Downloading the update")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName(release.version))
            val id = manager.enqueue(request)
            prefs(context).edit()
                .putLong(KEY_DOWNLOAD_ID, id)
                .putString(KEY_DOWNLOAD_VERSION, release.version)
                .apply()
            downloadedVersion = release.version
            downloading = true
            message = ""
            watch(context)
        } catch (_: Exception) {
            message = "Could not start the download. Open the release page instead."
        }
    }

    private fun watch(context: Context) {
        if (receiver != null) return
        val app = context.applicationContext
        val next = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val store = prefs(app)
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != store.getLong(KEY_DOWNLOAD_ID, -2L)) return
                val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                val version = store.getString(KEY_DOWNLOAD_VERSION, "") ?: ""
                var ok = false
                try {
                    manager?.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                            ok = status == DownloadManager.STATUS_SUCCESSFUL
                        }
                    }
                } catch (_: Exception) {
                    ok = false
                }
                downloading = false
                if (ok) {
                    downloadedVersion = version
                    notifyReady(app, version)
                } else {
                    message = "The update download did not finish. Try again."
                }
            }
        }
        receiver = next
        try {
            ContextCompat.registerReceiver(app, next, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Exception) {
            receiver = null
        }
    }

    private fun apkFile(context: Context, version: String): File? {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
        val file = File(dir, fileName(version))
        return if (file.exists()) file else null
    }

    private fun installIntent(context: Context, version: String): Intent? {
        val file = apkFile(context, version) ?: return null
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        } catch (_: Exception) {
            null
        }
    }

    /** Opens the system installer, or the "install unknown apps" switch first. */
    fun install(context: Context, version: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            try {
                val allow = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(allow)
                message = "Allow installs from Good Palantir, then tap Install again."
                return
            } catch (_: Exception) {
                // Fall through to the installer intent.
            }
        }
        val intent = installIntent(context, version) ?: return
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            message = "Open the update notification to install."
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A downloaded Good Palantir update, ready to install"
        }
        manager.createNotificationChannel(channel)
    }

    private fun notifyReady(context: Context, version: String) {
        ensureChannel(context)
        val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            message = "Update $version downloaded. Open Settings to install it."
            return
        }
        val intent = installIntent(context, version) ?: return
        val pending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(org.cloutyskies.goodpalantir.R.mipmap.ic_launcher)
            .setContentTitle("Good Palantir $version is ready")
            .setContentText("Tap to install the update.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: Exception) {
            // A missing notification permission leaves the Settings card.
        }
        message = "Update $version downloaded. Tap the notification to install."
    }

    /** The release notes, trimmed to a few readable lines for the card. */
    fun shortNotes(release: Release): String {
        val lines = release.notes.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("Install:") && !it.startsWith("#") }
        val text = lines.joinToString("\n")
        return if (text.length <= 320) text else text.take(320).substringBeforeLast(' ') + "…"
    }
}

/** The update card on Home: the new version, its notes and Download / Later. */
@Composable
fun GoodUpdateBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val release = GoodUpdates.available ?: return
    if (release.version == GoodUpdates.dismissedVersion) return
    GoodCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Update ${release.version} is available",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = goodSp(15f),
                )
                Text(
                    "You're on v${GoodUpdates.currentVersion(context)}",
                    fontSize = goodSp(12f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GoodPill(text = "New", color = GoodStyle.blue)
        }
        val notes = GoodUpdates.shortNotes(release)
        if (notes.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                notes,
                fontSize = goodSp(13f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoodPrimaryButton(
                if (GoodUpdates.downloading) "Downloading…" else "Download update",
                Modifier.weight(1f),
                enabled = !GoodUpdates.downloading,
            ) { GoodUpdates.download(context) }
            GoodSecondaryButton("Later", Modifier) { GoodUpdates.dismiss(context) }
        }
    }
}

/** The Settings card: the installed version, a manual check and the installer. */
@Composable
fun GoodAppUpdateCard() {
    val context = LocalContext.current
    val version = GoodUpdates.currentVersion(context)
    val release = GoodUpdates.available
    val newer = release != null && GoodUpdates.isNewer(release.version, version)
    GoodCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Good Palantir Android", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                Text("Version $version", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (newer) GoodPill(text = "Update ${release?.version ?: ""}", color = GoodStyle.blue)
        }
        if (GoodUpdates.message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                GoodUpdates.message,
                fontSize = goodSp(13f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (newer && release != null) {
            val notes = GoodUpdates.shortNotes(release)
            if (notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(notes, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodPrimaryButton(
                    if (GoodUpdates.downloading) "Downloading…" else "Download update",
                    Modifier.weight(1f),
                    enabled = !GoodUpdates.downloading,
                ) { GoodUpdates.download(context) }
                if (GoodUpdates.downloadedVersion == release.version) {
                    GoodSecondaryButton("Install", Modifier) { GoodUpdates.install(context, release.version) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        GoodSecondaryButton("Check for updates", Modifier.fillMaxWidth()) {
            GoodUpdates.check(context, force = true)
        }
    }
}
