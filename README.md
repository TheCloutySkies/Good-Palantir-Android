# Good Palantir for Android

Good Palantir for Android is the Android app and APK release repository for
[Good Palantir](https://github.com/TheCloutySkies/Good-Palantir).

The app packages the Good Palantir web app in a Capacitor 9 wrapper and adds
native Android screens written in Kotlin and Jetpack Compose. The web view stays
in the app as the React store, Firebase and API runtime.

- Android releases: https://github.com/TheCloutySkies/Good-Palantir-Android/releases
- Upstream Good Palantir: https://github.com/TheCloutySkies/Good-Palantir
- Android project: [`Documents/SuperMap/SuperMap/android`](Documents/SuperMap/SuperMap/android)
- Release workflow: [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml)
- Android setup and signing guide: [`Documents/SuperMap/SuperMap/PlayStore.md`](Documents/SuperMap/SuperMap/PlayStore.md)
- Full setup checklist: [`Documents/SuperMap/SuperMap/docs/ANDROID-SETUP-COMPLETE.md`](Documents/SuperMap/SuperMap/docs/ANDROID-SETUP-COMPLETE.md)

## Download and install

1. Open the [Releases](https://github.com/TheCloutySkies/Good-Palantir-Android/releases) page.
2. Download `good-palantir-<version>-android.apk` on the phone.
3. Open the file and allow installs from the browser or file manager when Android asks.
4. Install the Wear OS companion from `good-palantir-<version>-wear.apk` if you use a Wear watch.

The app supports Android 8.0 (API 26) and newer and targets Android 17 (API 37).
A release-signed APK installs over an older release-signed APK. A debug-signed
APK cannot install over a release build, so uninstall the old copy first if the
signing changed.

## What the app includes

Native Jetpack Compose screens cover Home, Maps, News, Crime Data, PPN, Batman
Mode, ThielBot, Tools and Resources, Search, Handover, Settings, Messenger and
Media Forensics. Alerts and Profile still use the web phone shell.

- Home has the Threat Summary, dashboard cards chosen in setup, headlines,
  earthquakes, markets and quick actions.
- Maps uses MapLibre with Dark Gray, OpenStreetMap, Hybrid and Topo raster
  basemaps. It shows community pins, Flock cameras with cluster counts and
  direction cones, live webcams, earthquake hazards, aircraft, place search,
  saved areas, a Center on me button and a Print sheet that builds a PDF.
- News has Good Palantir News, Videos, X and Broadcasts tabs, with search and
  topic filters for Good Palantir News. Stories, videos and broadcasts open in
  the in-app browser. Direct video files play in the ExoPlayer player.
- Crime Data has national figures, state and city figures, a state rate map that
  opens state details, and an offender search with a map and nearby lookup.
- Batman Mode has the case workspace with Evidence, Links, Timeline, Analysis
  and Report tabs, a case map, share links and report export.
- The in-app browser blocks third-party cookies, answers cookie banners with
  reject or necessary-only, blocks common ad and tracker hosts and uses Safe
  Browsing.
- Settings covers account sign-in, vault, profile, pals, storage, offline areas,
  backup and privacy. Email and anonymous accounts work without extra setup.
- Android extras include four home screen widgets, three Quick Settings tiles,
  app shortcuts, a share target, picture-in-picture video, offline refresh with
  WorkManager, and a Wear OS tile.

See [`PlayStore.md`](Documents/SuperMap/SuperMap/PlayStore.md) for the full list
of native screens and wiring.

## Repository layout

| Path | Contents |
| --- | --- |
| `.github/workflows` | Android release workflow and scheduled data, Firebase, OSINT and rules workflows |
| `Documents/SuperMap/SuperMap` | React and Vite web app, Capacitor config, Android and iOS projects |
| `Documents/SuperMap/SuperMap/android` | Android project, Gradle build, native Compose screens and Wear module |
| `Documents/SuperMap/SuperMap/android/app/src/main/java/org/cloutyskies/goodpalantir/native` | Native Android screens, plugins, widgets, tiles and stores |
| `Documents/SuperMap/SuperMap/ios` | Capacitor iOS project |
| `Documents/SuperMap/situational-awareness-api` | Node API for news, OSINT, maps, Crime Data and the Threat Summary |
| `High-Res_XP_Icons` | Icon source files |

## Build locally

Requirements:

- Node.js 24 (the release workflow uses Node 24)
- JDK 21
- Android SDK Platform 37.1 and Build Tools 37.0.0
- `ANDROID_HOME` pointing at the Android SDK, or an `android/local.properties` file with `sdk.dir`

Build the debug APK:

```bash
cd Documents/SuperMap/SuperMap
npm ci
npm run build:android
npx cap sync android
cd android
./gradlew :app:assembleDebug
```

The debug APK is written to
`Documents/SuperMap/SuperMap/android/app/build/outputs/apk/debug/app-debug.apk`.

For a release APK on this Mac, add the signing files described below and run
`./gradlew :app:assembleRelease`. The GitHub workflow does this for you and
also builds the Wear APK.

## Checks

Run the web checks from `Documents/SuperMap/SuperMap`:

```bash
npm run lint
npm run test:css
npm run test:console
npm run test:dedupe
npm run test:tour
npm run test:social
npm run test:e2ee
```

Run the Android unit tests from `Documents/SuperMap/SuperMap/android`:

```bash
./gradlew :app:testDebugUnitTest
```

Run the Firestore rules tests from `Documents/SuperMap/SuperMap` (needs the
Firebase CLI and Java):

```bash
npm run test:rules:install
npm run test:rules
```

Check the API files before a deploy:

```bash
cd Documents/SuperMap/situational-awareness-api
node --check services/threatSummary.js
node --check services/llmClient.js
```

## Releases

1. Commit the changes and push `main`.
2. Do one of these to start the release workflow:
   - Open **Actions**, select **Android APK release**, click **Run workflow**
     and enter a version such as `v0.4`. Leave the version blank to publish
     `v0.1.<run number>`.
   - Push a `release/vX.Y` branch, for example `release/v0.4`.
   - Push a tag, for example `git tag v0.4 && git push origin v0.4`.
3. The workflow runs `npm ci`, `npm run build:android`, `npx cap sync android`
   and Gradle on GitHub's runner. It attaches these files to the release:
   - `good-palantir-<version>-android.apk` or `good-palantir-<version>-android-debug.apk`
   - `good-palantir-<version>-wear.apk`

### Release signing

Add these repository secrets under **Settings, Secrets and variables, Actions**
to publish a release-signed APK:

| Secret | Purpose |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 of the upload keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias, usually `upload` |
| `ANDROID_KEY_PASSWORD` | Key password |
| `GOOGLE_SERVICES_JSON` | Firebase Android `google-services.json`, raw or base64 |

Without the four signing secrets the workflow publishes a debug-signed APK.
Without `GOOGLE_SERVICES_JSON`, email and anonymous accounts still work and
Google sign-in shows a configuration message.

## Repository secrets

These are the secrets used by the workflows. Values stay in GitHub and Render.

| Secret | Used by |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Android APK release signing |
| `ANDROID_KEYSTORE_PASSWORD` | Android APK release signing |
| `ANDROID_KEY_ALIAS` | Android APK release signing |
| `ANDROID_KEY_PASSWORD` | Android APK release signing |
| `GOOGLE_SERVICES_JSON` | Android native Google sign-in |
| `FIREBASE_SERVICE_ACCOUNT` | Firebase Admin SDK workers |
| `FIREBASE_PROJECT_ID` | Firestore project ID for the workers |
| `FIREBASE_STORAGE_BUCKET` | Storage bucket for the sweeper and storage audit |
| `ABUSE_CH_AUTH_KEY` | ThreatFox lookups |
| `URLHAUS_AUTH_KEY` | URLhaus lookups |
| `MEDIASTACK_API_KEY` | News snapshot collection |
| `NASA_API_KEY` | NASA snapshot collection |
| `FIRMS_MAP_KEY` | FIRMS fire snapshot collection |
| `EIA_API_KEY` | Energy snapshot collection |
| `ALPHAVANTAGE_API_KEY` | Market snapshot collection |
| `GROQ_API_KEY` | Snapshots and the Render Threat Summary |
| `CONFIG_WRITE_TOKEN` | Snapshot config writes |

Copy the Firebase and signing values from the upstream `Good-Palantir`
repository secrets. The setup guide lists the copy commands.

## Scheduled workflows

| Workflow | Schedule | Purpose |
| --- | --- | --- |
| Refresh data snapshots | Hourly at minute 0 | Collects a versioned data snapshot and publishes the `data` branch |
| API keepalive | Every 10 minutes | Keeps the Render API awake and warm |
| Admin worker | Every 5 minutes | Runs queued admin actions from Firestore |
| Firebase sweeper | Hourly at minute 0 | Deletes expired photos, album photos and drops |
| Firebase storage audit | Mondays at 09:00 UTC | Audits storage use and writes the upload pause flag |
| OpenOSINT passive scan | Every 5 minutes | Runs queued passive OpenOSINT scans |
| SpiderFoot passive scan | Every 5 minutes | Runs queued passive SpiderFoot scans |
| Person investigation | Every 15 minutes | Runs queued person lookups |
| ThreatFox enrichment | Every 15 minutes | Runs queued ThreatFox lookups |
| URLhaus enrichment | Every 15 minutes | Runs queued URLhaus lookups |
| Firestore rules tests | On rules changes and pull requests | Tests the Firestore rules on the emulator |
| Android APK release | `release/v*` branches, `v*` tags, or manual | Builds and publishes the Android and Wear APKs |

Workers that use the Firebase Admin SDK or abuse.ch need their secrets listed
above. Without them those runs fail after the install step.

## API and Threat Summary

The API lives in `Documents/SuperMap/situational-awareness-api` and is deployed
from the upstream `Good-Palantir` repository on Render.

Set `GROQ_API_KEY` in the Render service environment to use the model-written
Threat Summary. Leave the Ollama variables unset on Render. Without a Groq key the
API uses the local digest fallback. After a deploy, check the result with:

```bash
curl -s "https://supermap-api.onrender.com/api/threat-summary?refresh=1&wait=1" | python3 -m json.tool
```

The response should show `"method": "model"` and `"fallback": false`.

- Threat Summary setup: [`Documents/SuperMap/situational-awareness-api/docs/THREAT_SUMMARY_SETUP.md`](Documents/SuperMap/situational-awareness-api/docs/THREAT_SUMMARY_SETUP.md)
- Render persistent disk notes: [`Documents/SuperMap/situational-awareness-api/docs/RENDER_PERSISTENT_DISK.md`](Documents/SuperMap/situational-awareness-api/docs/RENDER_PERSISTENT_DISK.md)
- API performance notes: [`Documents/SuperMap/situational-awareness-api/PERFORMANCE.md`](Documents/SuperMap/situational-awareness-api/PERFORMANCE.md)

## More docs

- Full Android setup checklist: [`Documents/SuperMap/SuperMap/docs/ANDROID-SETUP-COMPLETE.md`](Documents/SuperMap/SuperMap/docs/ANDROID-SETUP-COMPLETE.md)
- Android screens, signing and widgets: [`Documents/SuperMap/SuperMap/PlayStore.md`](Documents/SuperMap/SuperMap/PlayStore.md)
- Firebase project setup: [`Documents/SuperMap/SuperMap/docs/firebase-setup.md`](Documents/SuperMap/SuperMap/docs/firebase-setup.md)
- iPhone wrapper: [`Documents/SuperMap/SuperMap/IOS.md`](Documents/SuperMap/SuperMap/IOS.md)
- Desktop app start guide: [`Documents/SuperMap/README.md`](Documents/SuperMap/README.md)

## Keeping in step with upstream

This repository carries the Android app and the shared source in
`Documents/SuperMap`. The website, iPhone and API changes belong in the upstream
`Good-Palantir` repository.

Add the upstream remote once, then merge it into this repository:

```bash
git remote add upstream https://github.com/TheCloutySkies/Good-Palantir.git
git fetch upstream
git merge upstream/main
git push origin main
```

If the upstream remote already exists, skip the first command. Android-only work
belongs on this repository's `main` branch. API changes made here must also be
copied to the upstream repository so Render deploys them.
