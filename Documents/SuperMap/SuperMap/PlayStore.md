# Good Palantir on Android: APK, GitHub Releases and the Play Store

Good Palantir is the same React build in a Capacitor 9 wrapper. The iPhone
project lives in `ios/App`; Android now has its own Capacitor project in
`android/`, and the GitHub Actions workflow `.github/workflows/android-release.yml`
builds the APK on GitHub's runner and attaches it to a GitHub Release.

## What is wired on Android

- `capacitor.config.json`: app id `org.cloutyskies.goodpalantir`, name "Good
  Palantir", `webDir: "dist"`, `androidScheme: "https"`, the Firebase
  Authentication Google provider, and mixed content allowed so RSS stills can use
  plain HTTP.
- `android/` is generated with Capacitor 9.2.0 (AGP 9.4.1, Gradle 9.8.2,
  compileSdk 37.1, targetSdk 37, minSdk 26). It uses JDK 21.
- `src/lib/nativePlatform.js` has `isIosNativeApp()`,
  `isAndroidNativeApp()` and `usesNativeScreen(name)`. `usesNativeScreen` is
  true for every iPhone screen and for Android screens whose Jetpack Compose
  version has landed; other Android routes keep the web phone shell.
- Native Android UI (Jetpack Compose) sits in
  `android/app/src/main/java/org/cloutyskies/goodpalantir/native/` above the
  Capacitor WebView. The WebView stays alive as the React store, Firebase and
  API runtime, matching how the iPhone keeps its WKWebView behind SwiftUI.
  `GoodPhonePlugin.kt` implements the same `GoodPhone` methods/events as
  `GoodPhonePlugin.swift`; `Mobile*Native.jsx` remains the payload/action
  contract.
- Native Compose screens enabled for Android: **Home**, **Tools and
  Resources**, **Handover**, **Search**, **News**, **Crime**, **Account/Settings**,
  **Messenger**, **ThielBot**, **Maps**, **PPN** and **Forensics**. Maps draws
  on MapLibre Android with the keyless Dark Gray, OpenStreetMap, Hybrid and
  Topo raster basemaps, community pins, Flock cameras with cluster counts and
  direction cones, live webcams, earthquake hazards, aircraft, place search,
  saved areas, Center on me and the Print sheet (PDF through `PdfDocument`,
  shared or saved with SAF). PPN covers the feed, bulletins and comments,
  groups and threads, albums with photo uploads, pals, profile editing and
  statuses. News has search and topic filters, in-app video playback and in-app
  browser links; the in-app browser refuses third-party cookies, answers cookie
  banners with reject or necessary-only, blocks common ad and tracker hosts and
  uses Safe Browsing. The native UI uses Material 3 / Material You
  dynamic color with a branded fallback, standard Material 3 controls and the
  existing custom bottom tabs / All Screens sheet. The theme, accent, text size
  and layout prefs (`GoodPrefs.kt`) stay in step with the web shell. Vault
  unlock uses BiometricPrompt with the passcode fallback; News videos use
  Media3 ExoPlayer with browser fallback; ThielBot calls the Render API from
  Kotlin. Android's hardware Back closes the Compose screen first and minimizes
  from Home.
- Batman Mode and Forensics are native Compose screens.
  `BatmanScreen.kt`/`BatmanMap.kt` cover cases, the iOS-style workspace
  (Evidence, Links, Timeline, Analysis, Report), links, ThielBot analysis,
  reports and the MapLibre case map. `ForensicsScreen.kt` with
  `ImageLab.kt`/`AudioBench.kt`/`AudioDsp.kt` covers the image lab, audio
  waveform, spectrogram, playback, levels, PNG/CSV exports and image report
  PDF.
- First-run setup: the six-step `GoodCustomizeFlow` (welcome, look, tabs,
  dashboard cards, area with the notification permission, ready) shows on
  first launch, and Settings → Privacy → Replay customization brings it back.
- Offline areas, background refresh and notifications: `OfflineStore` keeps
  My area and saved areas, downloads the keyless Dark Gray tiles inside the
  radius and reads local alerts/news; `OfflineRefreshWorker` runs every 30
  minutes with WorkManager and posts local notifications for threat level,
  Doomsday Clock, saved-area alerts and completed downloads. Live Updates
  progress notifications follow offline refreshes and ThielBot answers.
  Settings → Offline manages the areas, the alerts switch and a refresh now.
- Backup and restore: Settings → Offline exports the look, layout, bottom
  tabs, cards and offline areas to a JSON file through the Storage Access
  Framework, imports it back and shares a copy.
- Browser and shortcuts: external links open in the in-app browser
  (`GoodBrowserScreen.kt`) with the Share and Open in browser buttons as the way
  out, the five quick actions (Threat Summary, ThielBot, Flock Cameras, Print Map, Messages)
  are static shortcuts in `res/xml/shortcuts.xml`, recent Batman cases are
  dynamic shortcuts, and `goodpalantir://open?path=...` deep links route to the
  matching screen. Notifications, widgets and Quick Settings tiles use the same
  route.
- Sign-in: Credential Manager offers to save and fill the password, and the
  email/password fields carry Compose autofill hints. Full passkey (WebAuthn)
  sign-in still needs relying-party endpoints on the API; the Android side is
  ready for it once those exist.
- Android-only surfaces: four Glance home screen widgets (Threat Summary,
  Headlines, Earthquakes, Cases), three Quick Settings tiles (Threat Summary,
  ThielBot, Flock Cameras), a share target for links, text and photos (routes
  to Vault, a Batman case or Forensics and copies the content to the
  clipboard), a Wear OS companion tile in `android/wear` (threat level,
  Doomsday Clock and top headline), Picture-in-Picture for News videos and the
  webcam sheet, and two-pane Messenger on tablets and foldables with keyboard
  shortcuts (Ctrl+K, M, N, T, B, S and Esc).
- `/news/videos`, `/news/x`, `/news/broadcasts`, `/search` and `/handover` have
  phone-screen routes; the Maps and News sub-tabs are reachable from the native
  tab bars.
- `@capacitor-firebase/authentication` signs in with Google on Android when
  `google-services.json` is packaged. Without it, `GoodPalantirApp.java`
  initializes the default Firebase app from public project values, so email,
  anonymous accounts and Firestore still work and the app does not crash at
  startup; Google sign-in shows a configuration message instead.
- `android/app/src/main/res` carries the Good Palantir launcher icon, adaptive
  icon and splash screens generated from the iOS icon, plus the notification
  icon, the shortcut and widget definitions and the Quick Settings tiles.

What still uses the web phone shell on Android: Alerts and Profile. All other
routes above have native Compose screens; anything not in the set keeps its web
fallback.

## Put an APK on GitHub Releases

1. Commit the changes and push `main` to GitHub.
2. Open the repository on GitHub → **Actions** → **Android APK release** →
   **Run workflow**.
   - Leave `version` blank to publish `v0.1.<run number>`, or type a tag such
     as `v1.0.0`.
   - You can also push a tag (`git tag v1.0.0 && git push origin v1.0.0`) and
     the workflow runs by itself.
3. When it finishes, the APK is attached to **Releases** on the repository.
   Download it on the Android phone, open it and allow "install unknown apps".

No Android Studio or Android SDK is needed on this Mac for that path: the
workflow installs JDK 21, Android SDK Platform 37.1 and Build Tools 37.0.0 on
the runner, runs `npm run build:android`, `npx cap sync android`, then
`./gradlew assembleRelease` (or `assembleDebug` when signing secrets are
missing) and publishes the artifact.

### Optional repository secrets

Add these under GitHub → Settings → Secrets and variables → Actions.

For a release-signed APK that can update over future releases:

1. Make an upload key once, in Terminal (keep it and its passwords safe):

   ```bash
   keytool -genkeypair -v -keystore ~/goodpalantir-upload.jks \
     -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   base64 -i ~/goodpalantir-upload.jks | pbcopy
   ```

2. Add these repository secrets:
   - `ANDROID_KEYSTORE_BASE64` — the base64 text copied above (one line or
     wrapped; the workflow decodes both).
   - `ANDROID_KEYSTORE_PASSWORD` — the keystore password.
   - `ANDROID_KEY_ALIAS` — `upload` (or your alias).
   - `ANDROID_KEY_PASSWORD` — the key password.

Without those four secrets the workflow still publishes an installable APK,
but it is debug-signed, so a later build signed with a different key cannot
update over it by sideloading.

For native Google sign-in, also add `GOOGLE_SERVICES_JSON`:

1. In Firebase console → project `good-palantir` → **Add app → Android**.
   Package name: `org.cloutyskies.goodpalantir`.
2. Add the SHA-1 of the key that signs the APK. For sideloaded releases that is
   your upload key:
   ```bash
   keytool -list -v -keystore ~/goodpalantir-upload.jks -alias upload | grep SHA1
   ```
   Paste the SHA-1 into Firebase → Project settings → Your Android app. (Add
   the Play App Signing SHA-1 too if you later ship through Google Play.)
3. Enable **Google** under Firebase Authentication → Sign-in method.
4. Download `google-services.json` and save its whole contents as the
   `GOOGLE_SERVICES_JSON` secret. The workflow accepts the JSON itself or its
   base64 encoding, writes it to `android/app/google-services.json`, and
   packages it. Google sign-in then uses the Android account picker; email and
   anonymous accounts work with or without it.

The same `google-services.json` can be placed at `android/app/google-services.json`
(local, gitignored) for local builds.

If you use email/password or anonymous accounts without Google sign-in, no
Firebase secret is required; `.env.android` carries the public Firebase client
config used by the JS SDK.

## Local build (optional)

Install Android Studio (current), JDK 21 and Android SDK Platform 37.1 + Build
Tools 37.0.0. Then from this folder (`Documents/SuperMap/SuperMap`):

```bash
npm install
npm run android:sync          # build web with mode android + cap sync android
cd android
./gradlew assembleDebug       # debug APK
# or, with android/key.properties pointing at your keystore:
./gradlew assembleRelease -PappVersionCode=1 -PappVersionName=1.0.0
```

Outputs are under `android/app/build/outputs/apk/debug/app-debug.apk` and
`android/app/build/outputs/apk/release/app-release.apk`; the Wear OS companion
APK is `android/wear/build/outputs/apk/debug/wear-debug.apk` (`./gradlew :wear:assembleDebug`). Install with
`adb install -r <apk>`, or copy the APK to the phone and open it.

For a local release build, create `android/key.properties` (gitignored):

```properties
storeFile=/Users/cloutyskies/goodpalantir-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

`storeFile` may be absolute or relative to the `android/` folder.

## Google Play (when ready)

1. With the same upload key configured, build the Play bundle:
   ```bash
   cd android
   ./gradlew bundleRelease -PappVersionCode=1 -PappVersionName=1.0.0
   ```
   The AAB is `android/app/build/outputs/bundle/release/app-release.aab`.
2. In Google Play Console create the app (package
   `org.cloutyskies.goodpalantir`) and upload the AAB to internal testing.
3. Add the Play App Signing SHA-1 to the Firebase Android app and download a
   fresh `google-services.json` for Play-distributed builds, otherwise Google
   sign-in fails only on Play-installed builds.
4. Fill in the store listing, privacy policy, Data safety and content rating
   forms. A personal (non-business) Play account needs a closed test with at
   least 12 testers for 14 days before production.
