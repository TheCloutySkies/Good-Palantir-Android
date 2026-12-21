package org.cloutyskies.goodpalantir.native

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import java.io.ByteArrayInputStream
import java.net.URI

/**
 * One in-app browser screen for every external link on Android, matching
 * GoodBrowserView on the iPhone. Third-party cookies are refused, consent
 * banners are answered with "reject / only necessary", and common ad and
 * tracker hosts never load. The page stays inside Good Palantir; the share
 * button and the open-in-browser button are the only ways out.
 */
object GoodBrowserState {
    var goBack: (() -> Boolean)? = null
    var goForward: (() -> Boolean)? = null
    var reload: (() -> Unit)? = null
    var currentUrl: String = ""

    fun handleBack(): Boolean = goBack?.invoke() ?: false
    fun clear() {
        goBack = null
        goForward = null
        reload = null
    }
}

private val BLOCKED_HOSTS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "google-analytics.com",
    "googletagmanager.com",
    "googletagservices.com",
    "adservice.google.com",
    "adsrvr.org",
    "amazon-adsystem.com",
    "criteo.com",
    "criteo.net",
    "taboola.com",
    "outbrain.com",
    "pubmatic.com",
    "rubiconproject.com",
    "openx.net",
    "casalemedia.com",
    "contextweb.com",
    "gumgum.com",
    "sharethrough.com",
    "teads.tv",
    "spotxchange.com",
    "spotx.tv",
    "quantserve.com",
    "scorecardresearch.com",
    "comscore.com",
    "hotjar.com",
    "clarity.ms",
    "connect.facebook.net",
    "pixel.facebook.com",
    "an.facebook.com",
    "bat.bing.com",
    "ads.linkedin.com",
    "snap.licdn.com",
    "analytics.tiktok.com",
    "ads.tiktok.com",
    "trk.klaviyo.com",
    "static.chartbeat.com",
    "cmp.quantcast.com",
    "cdn.onesignal.com",
    "static.doubleclick.net",
)

private val TRANSPARENT_GIF = Base64.decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7", Base64.DEFAULT)

private fun blockedHost(host: String?): Boolean {
    val value = host?.lowercase()?.removePrefix("www.") ?: return false
    return BLOCKED_HOSTS.any { value == it || value.endsWith(".$it") }
}

private fun mimeFor(path: String?): String {
    val lower = path?.lowercase().orEmpty()
    return when {
        lower.contains(".png") -> "image/png"
        lower.contains(".jpg") || lower.contains(".jpeg") -> "image/jpeg"
        lower.contains(".webp") -> "image/webp"
        lower.contains(".gif") -> "image/gif"
        lower.contains(".css") -> "text/css"
        lower.contains(".json") -> "application/json"
        lower.contains(".svg") -> "image/svg+xml"
        lower.endsWith(".js") || lower.contains(".js?") -> "application/javascript"
        else -> "application/javascript"
    }
}

/** The privacy script: hides ad slots and clicks the "reject / necessary only" button. */
private const val GOOD_PRIVACY_JS = """
(function () {
  if (window.__goodPalantirPrivacy) return;
  window.__goodPalantirPrivacy = true;
  function hideAds() {
    if (document.getElementById('gp-ad-css')) return;
    var style = document.createElement('style');
    style.id = 'gp-ad-css';
    style.textContent = 'ins.adsbygoogle,.adsbygoogle,.ad-slot,.ad-banner,.advertisement,.ad-container,.sponsored-ad,[id^="google_ads_iframe"],iframe[src*="doubleclick"],iframe[src*="googlesyndication"]{display:none!important;visibility:hidden!important;height:0!important;}';
    (document.head || document.documentElement).appendChild(style);
  }
  function clickConsent() {
    var selectors = ['#onetrust-reject-all-handler','.ot-pc-refuse-all-handler','#CybotCookiebotDialogBodyButtonDecline','#CybotCookiebotDialogBodyLevelButtonLevelOptinDeclineAll','#didomi-notice-disagree-button','.didomi-continue-without-agreeing','button[data-testid="reject-all-button"]','button[data-testid="cookie-banner-reject"]','button[aria-label*="Reject" i]','button[aria-label*="Decline" i]','button[aria-label*="Deny" i]'];
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el && el.offsetParent !== null) { el.click(); return true; }
    }
    var labels = ['reject all','decline all','reject','decline','only necessary','necessary only','essential only','refuse all','deny all','save preferences'];
    var buttons = document.querySelectorAll('button, a[role="button"], [role="button"]');
    for (var j = 0; j < buttons.length; j++) {
      var b = buttons[j];
      var text = (b.innerText || b.textContent || '').trim().toLowerCase();
      if (text.length > 0 && text.length < 40 && labels.indexOf(text) >= 0 && b.offsetParent !== null) { b.click(); return true; }
    }
    return false;
  }
  function pass() { hideAds(); clickConsent(); }
  pass();
  var runs = 0;
  var timer = setInterval(function () { pass(); runs += 1; if (runs > 14) clearInterval(timer); }, 700);
  try {
    new MutationObserver(function () { pass(); }).observe(document.documentElement, { childList: true, subtree: true });
  } catch (e) {}
})();
"""

private fun openInSystemBrowser(context: android.content.Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
        // No browser in this profile.
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoodBrowserScreen(
    url: String,
    initialTitle: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val host = remember(url) { try { URI(url).host?.removePrefix("www.").orEmpty() } catch (_: Exception) { "" } }
    var title by remember(url) { mutableStateOf(initialTitle.ifBlank { host }) }
    var address by remember(url) { mutableStateOf(url) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0.08f) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var reloadKey by remember { mutableIntStateOf(0) }

    val webView = remember(url) {
        CookieManager.getInstance().apply { setAcceptCookie(true) }
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(android.graphics.Color.rgb(13, 14, 18))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.loadsImagesAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.mediaPlaybackRequiresUserGesture = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = (newProgress / 100f).coerceIn(0.05f, 1f)
                    loading = newProgress < 100
                }

                override fun onReceivedTitle(view: WebView?, newTitle: String?) {
                    val next = newTitle?.trim().orEmpty()
                    if (next.isNotEmpty()) title = next
                }

                // Keep location and camera prompts from leaking a location:
                // the native pages hand the map its own place.
                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?,
                ) {
                    callback?.invoke(origin, false, false)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.deny()
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    if (target.isBlank()) return false
                    if (target.startsWith("http://") || target.startsWith("https://")) return false
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: Exception) {
                        // Unknown scheme: keep the page.
                    }
                    return true
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    if (request == null) return null
                    if (request.isForMainFrame) return null
                    val uri = request.url
                    if (!blockedHost(uri.host)) return null
                    val mime = mimeFor(uri.path)
                    val bytes = if (mime.startsWith("image/")) TRANSPARENT_GIF else ByteArray(0)
                    return WebResourceResponse(mime, "utf-8", ByteArrayInputStream(bytes))
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    loading = true
                    error = ""
                    if (!url.isNullOrBlank()) {
                        address = url
                        GoodBrowserState.currentUrl = url
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    loading = false
                    progress = 1f
                    if (!url.isNullOrBlank()) {
                        address = url
                        GoodBrowserState.currentUrl = url
                    }
                    canBack = view?.canGoBack() == true
                    canForward = view?.canGoForward() == true
                    view?.evaluateJavascript(GOOD_PRIVACY_JS, null)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        loading = false
                        error = errorResponse?.description?.toString().orEmpty().ifBlank { "This page did not load." }
                    }
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, sslError: SslError?) {
                    handler?.cancel()
                    loading = false
                    error = "This page has a certificate problem."
                }
            }
            loadUrl(url)
            GoodBrowserState.currentUrl = url
            GoodBrowserState.goBack = {
                if (canGoBack()) {
                    goBack()
                    true
                } else {
                    false
                }
            }
            GoodBrowserState.goForward = { canGoForward() }
            GoodBrowserState.reload = { reload() }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            GoodBrowserState.clear()
            try {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.destroy()
            } catch (_: Exception) {
                // The page was already detached.
            }
            CookieManager.getInstance().flush()
        }
    }

    LaunchedEffect(reloadKey) {
        if (reloadKey > 0) {
            error = ""
            loading = true
            webView.loadUrl(url)
        }
    }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = title.ifBlank { host.ifBlank { "Browser" } },
                subtitle = address.removePrefix("https://").removePrefix("http://").let { if (it.length > 60) it.take(57) + "…" else it },
                leading = {
                    TextButton(onClick = onClose) {
                        Text("Done", color = GoodStyle.blue, fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                    }
                },
                trailing = {
                    if (canBack) {
                        GoodBarButton("‹", "Back in page") {
                            webView.goBack()
                            canBack = webView.canGoBack()
                            canForward = webView.canGoForward()
                        }
                    }
                    GoodBarButton("↻", "Reload") {
                        error = ""
                        loading = true
                        webView.reload()
                    }
                    GoodBarButton("⤴", "Share") {
                        shareBrowserUrl(context, address, title)
                    }
                    GoodBarButton("↗", "Open in browser") { openInSystemBrowser(context, address) }
                },
            )
        },
    ) {
        if (loading) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = GoodStyle.blue,
            )
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            if (error.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("This page did not load", fontSize = goodSp(18f), fontWeight = FontWeight.Bold, color = GoodStyle.ink)
                        Text(
                            error,
                            fontSize = goodSp(14f),
                            color = GoodStyle.dim,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoodPrimaryButton("Retry") {
                                error = ""
                                loading = true
                                reloadKey += 1
                            }
                            GoodSecondaryButton("Open in browser") { openInSystemBrowser(context, address) }
                        }
                    }
                }
            }
        }
    }
}

private fun shareBrowserUrl(context: android.content.Context, url: String, title: String) {
    try {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(send, "Share this page").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        // Nothing can receive the share.
    }
}
