package org.cloutyskies.goodpalantir

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.core.view.WindowCompat
import com.getcapacitor.BridgeActivity
import org.cloutyskies.goodpalantir.native.BatmanNativePlugin
import org.cloutyskies.goodpalantir.native.GoodAppState
import org.cloutyskies.goodpalantir.native.GoodFirstRun
import org.cloutyskies.goodpalantir.native.GoodNotifications
import org.cloutyskies.goodpalantir.native.GoodPhonePlugin
import org.cloutyskies.goodpalantir.native.GoodPip
import org.cloutyskies.goodpalantir.native.GoodRoutes
import org.cloutyskies.goodpalantir.native.GoodShareTarget
import org.cloutyskies.goodpalantir.native.GoodUpdates
import org.cloutyskies.goodpalantir.native.GoodWork
import org.cloutyskies.goodpalantir.native.NativeScreenHost
import org.cloutyskies.goodpalantir.native.OfflineStore
import org.json.JSONObject

class MainActivity : BridgeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        registerPlugin(GoodPhonePlugin::class.java)
        registerPlugin(BatmanNativePlugin::class.java)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        NativeScreenHost.attach(this)
        OfflineStore.init(this)
        GoodNotifications.ensureChannels(this)
        GoodWork.schedule(this)
        GoodUpdates.onLaunch(this)
        // Deep links, widget taps and quick actions arrive as goodpalantir://open?path=...
        GoodRoutes.handleIntent(intent)
        // The Android share sheet sends links, text and photos into the app.
        if (!GoodShareTarget.handleIntent(this, intent)) {
            GoodFirstRun.maybeShow()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!GoodShareTarget.handleIntent(this, intent)) {
            GoodRoutes.handleIntent(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        GoodAppState.inForeground = true
    }

    override fun onPause() {
        GoodAppState.inForeground = false
        super.onPause()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        GoodPip.inPip = isInPictureInPictureMode
    }

    /** Keyboard shortcuts for tablets, Chromebooks and keyboards. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.isCtrlPressed) {
            val path = when (event.keyCode) {
                KeyEvent.KEYCODE_K -> "/search-results"
                KeyEvent.KEYCODE_M -> "/maps"
                KeyEvent.KEYCODE_N -> "/news"
                KeyEvent.KEYCODE_T -> "/thielbot"
                KeyEvent.KEYCODE_B -> "/batman/investigate"
                KeyEvent.KEYCODE_S -> "/settings"
                else -> null
            }
            if (path != null) {
                GoodRoutes.route(JSONObject().put("path", path))
                return true
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            val top = NativeScreenHost.entriesSnapshot().lastOrNull()
            if (top != null) {
                top.onBack?.invoke()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        NativeScreenHost.detach(this)
        super.onDestroy()
    }
}
