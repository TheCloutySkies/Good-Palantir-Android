# Good Palantir Android: v0.5 status and checks

What is done, what is still open, and how to check each part. Do the open
sections in order.

---

## 1. Workers: all passing after FIREBASE_SERVICE_ACCOUNT was refreshed

The workers failed because of the repository secrets. You refreshed
`FIREBASE_SERVICE_ACCOUNT` on 2026-12-22, and the six push-triggered workers
all passed at 03:56 UTC:

| Workflow | Result |
| --- | --- |
| Firebase sweeper | success |
| Firebase storage audit | success |
| ThreatFox enrichment | success |
| URLhaus enrichment | success |
| Person investigation | success |
| OpenOSINT passive scan | success |

Admin worker and SpiderFoot passive scan have no push trigger. They read the
same `FIREBASE_SERVICE_ACCOUNT` and `FIREBASE_PROJECT_ID`, so they pass on
their next scheduled run, or run them from the Actions page (Run workflow) to
confirm. These are the secrets each workflow reads:

| Workflow | Secrets |
| --- | --- |
| Admin worker | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID` |
| Firebase sweeper | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID`, `FIREBASE_STORAGE_BUCKET` |
| Firebase storage audit | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID`, `FIREBASE_STORAGE_BUCKET` |
| ThreatFox enrichment | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID`, `ABUSE_CH_AUTH_KEY`, `URLHAUS_AUTH_KEY` |
| URLhaus enrichment | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID`, `URLHAUS_AUTH_KEY` |
| Person investigation | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID` |
| SpiderFoot passive scan | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID` |
| OpenOSINT passive scan | `FIREBASE_SERVICE_ACCOUNT`, `FIREBASE_PROJECT_ID` |
| Refresh data snapshots | `CONFIG_WRITE_TOKEN`, `GROQ_API_KEY`, `ALPHAVANTAGE_API_KEY`, `EIA_API_KEY`, `FIRMS_MAP_KEY`, `MEDIASTACK_API_KEY`, `NASA_API_KEY` |

The values must match the upstream `Good-Palantir` repository:

| Secret | Value |
| --- | --- |
| `FIREBASE_SERVICE_ACCOUNT` | The service-account JSON, pasted raw (it starts with `{`) |
| `FIREBASE_PROJECT_ID` | `good-palantir` |
| `FIREBASE_STORAGE_BUCKET` | `good-palantir.firebasestorage.app` |
| `ABUSE_CH_AUTH_KEY` | Your Auth-Key from https://auth.abuse.ch/ |
| `URLHAUS_AUTH_KEY` | The same abuse.ch Auth-Key |
| `ANDROID_KEYSTORE_BASE64` | Base64 of `upload-keystore.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `upload` |
| `ANDROID_KEY_PASSWORD` | Key password |
| `GOOGLE_SERVICES_JSON` | `google-services.json` (raw JSON or base64), see section 4 |

`FIREBASE_SERVICE_ACCOUNT` must be the raw service-account JSON (it starts with
`{`); a base64 value or a re-quoted copy makes the scripts exit after about a
second. Trigger each worker again after a secret change:

```bash
for w in "Admin worker" "ThreatFox enrichment" "Person investigation" "SpiderFoot passive scan" "URLhaus enrichment" "OpenOSINT passive scan" "Firebase sweeper"; do
  gh workflow run "$w" --repo TheCloutySkies/Good-Palantir-Android
done
gh run list --repo TheCloutySkies/Good-Palantir-Android --limit 10
```

The workflow action versions are already on `actions/checkout@v7` and
`actions/setup-node@v7` (Node 24 runtime); the Node 20 deprecation warning is
gone. The scripts themselves still run on Node 20.

---

## 2. Render API: the fixed API files are live, the Groq key is not set

### 2a. The API files

The two fixed files (`threatSummary.js` and `llmClient.js`) were pushed to the
upstream `Good-Palantir` repository on `main` (commit `804320b`, "Sharper
Threat Summary prompt, fallback and web sources"), and Render redeployed from
it. The live API now answers with the new fallback text from
`threatSummary.js`, so the deploy is confirmed. The project repository has the
same files.

### 2b. Set the key on Render

1. Open https://dashboard.render.com and the `situational-awareness-api` service.
2. **Environment** then **Add Environment Variable**.
3. Add:

| Key | Value |
| --- | --- |
| `GROQ_API_KEY` | your Groq API key from https://console.groq.com |
| `GROQ_THREAT_MODEL` | `openai/gpt-oss-20b` (optional, default) |
| `GROQ_THREAT_BACKUP_MODEL` | `qwen/qwen3.8-27b` (optional, default) |

Leave `OLLAMA_BASE_URL` and `OLLAMA_THREAT_MODEL` blank on Render. Click
**Save Changes** (Render redeploys automatically).

### 2c. Check that the model answer is live

```bash
curl -s "https://supermap-api.onrender.com/api/threat-summary?refresh=1&wait=1" \
  | python3 -m json.tool | less
```

Look for `"method": "model"` and `"fallback": false`. If it still says
`"method": "digest"`, check the Render **Logs** for the Groq key, the model name
or the 28-call/24h budget.

---

## 3. Releases: v0.6 is current

v0.6 is published (auto update, the new bottom bar with the All screens grid,
X Posts and the Firebase cache and backlog work):
https://github.com/TheCloutySkies/Good-Palantir-Android/releases/tag/v0.6

| Asset | Size |
| --- | --- |
| `good-palantir-0.6-android.apk` | 63.4 MB |
| `good-palantir-0.6-wear.apk` | 5.0 MB |

Its release notes say **Signing: release key from repository secrets** and
**Google Sign-In: packaged with Firebase `google-services.json`**. Install this
one on the phone: tap the APK, allow your browser to install unknown apps,
then **Install**. The first v0.5 run failed at the Gradle step; the rerun on the
same commit passed, and the workflow now writes the Firebase config and any
build error into the run Summary.

v0.4 (no Google config):
https://github.com/TheCloutySkies/Good-Palantir-Android/releases/tag/v0.4

The release was built from commit `dd2b535` on the `release/v0.4` branch, the
same commit as `main`.

If you need a local debug APK instead:

```bash
cd /Users/cloutyskies/Good-Palantir-Android/Documents/SuperMap/SuperMap
npm ci
npm run build:android
npx cap sync android
cd android
JAVA_HOME="$HOME/Library/Application Support/FreeMilk/PCChats/4AF36721-7001-4A2E-BC82-7960607B5983/scratchpad/jdk21/Contents/Home" \
ANDROID_HOME="$HOME/Library/Android/sdk" \
./gradlew :app:assembleDebug
```

The debug APK is at
`Documents/SuperMap/SuperMap/android/app/build/outputs/apk/debug/app-debug.apk`.

---

## 4. Google Sign-In: provider on, v0.5 packaged, fingerprints missing

Status on 2026-12-22:

- The Google provider is enabled in Firebase Authentication. A sign-in probe
  (`accounts:createAuthUri` with `providerId=google.com`) answers with the web
  OAuth client `619684159362-lg95n2sgh4aon3b9pb54djkpoh1f0va9.apps.googleusercontent.com`.
- `GOOGLE_SERVICES_JSON` is in the repository secrets, and the v0.5 APK was
  built with it: the release notes say "Google Sign-In: packaged with Firebase
  `google-services.json`". The v0.5 APK is signed with the release key.
- The one `google-services.json` on this Mac (`~/Downloads/google-services.json`,
  dated 2026-12-21 05:27 UTC) holds only the web OAuth client (`client_type`
  3). It has no Android OAuth client with a certificate hash, so no signing
  fingerprint was registered for the Android app when the file was downloaded.
  If the secret was set from this file, Google Sign-In on the phone fails with
  DEVELOPER_ERROR (10).

What is left:

1. Open https://console.firebase.google.com/project/good-palantir/settings/general
2. Scroll to **Your apps** and open the Android app `org.cloutyskies.goodpalantir`
   (add it there first if it is not listed).
3. Add these fingerprints of the v0.5 release key:
   - SHA-1: `4D:1C:BD:6A:99:AD:73:D7:05:94:33:4D:C4:E2:A1:0B:EE:7E:91:60`
   - SHA-256: `C7:88:7F:5B:E0:0C:98:A8:0A:3C:5C:A4:60:FD:F1:3B:4F:9A:16:5B:0B:D4:1C:48:84:55:3F:6C:DE:B1:84:DB`
4. Download the updated `google-services.json` and replace the secret:

```bash
gh secret set GOOGLE_SERVICES_JSON --repo TheCloutySkies/Good-Palantir-Android < <(base64 -i ~/Downloads/google-services.json)
```

5. Trigger a new APK release (push a `release/v0.6` branch). The workflow packs
   the new file, and the run Summary lists the config's packages and certificate
   hashes from the "Check the Firebase Android config" step.
6. Install the new APK and tap the Google button.

No app code change is needed: the button calls the native
`@capacitor-firebase/authentication` Google sign-in.

---

## 5. What to check in the new APK

- **Setup saves:** clear app data, run setup again, hide all but two dashboard
  cards. Home shows only those two.
- **PPN:** the PPN tab and button say PPN and open the native Android screen.
- **News:** the first tab reads **Good Palantir News**; the search field and
  topic chips filter the stories; stories, videos and broadcasts open in the
  in-app browser (direct video files still play in the in-app player).
- **In-app browser:** every tool and headline link opens with a **Done** header
  inside Good Palantir; third-party cookies are refused, consent banners are
  answered with reject/necessary-only, and common ad and tracker hosts are
  dropped.
- **Maps:** search pill, bottom tabs, `+` pin button and a formatted Map sheet
  (map mode, base map, layers, saved areas). Flock mode shows cluster numbers
  and camera cones; Webcams mode no longer says "Flock is waking up".
- **Crime Data:** Map tab draws coloured state shapes with abbreviation bubbles;
  tap a state or bubble for rates and its cities. Offenders tab has a map,
  metro count markers, name search on typing and the location button.
- **Batman Mode:** the case workspace has the iOS framework: Evidence, Links,
  Timeline (grouped by year), Analysis and Report tabs, a search in evidence,
  and an overflow menu for edit, share and delete.
- **ThielBot:** the intro text matches the iOS version.
- **Transitions:** base tabs cross-fade and the first Home cards fade and lift
  in.
- **Threat Summary:** after section 2, the card lists concrete, clean top
  developments; no more "strongest development in the current record" text or
  stock-chart filler.

## 6. Emulator checks so far

Checked on the Pixel emulator with the debug build (`dd2b535`):

- **Maps Center on me:** after a mock location in Austin, the map moves from
  the world view to Austin at street zoom.
- **Flock mode:** the camera count reads 5 at street zoom and 449 zoomed out;
  cluster bubbles show their counts (2 to 127 in the Texas view); the two
  single cameras in that view draw their blue direction cones. A bug was fixed
  during this pass: the cone source was never filled because the feature push
  used the wrong source id (`good-cameras-cones` instead of `good-cones`).
- **Map sheet:** map mode rows, base map grid, layers and saved areas all
  render, and the Flock row switches the mode.
- **News search and chips:** typing `ukraine` leaves 10 stories; Clear brings
  back 120; Markets leaves 29 stories; Politics leaves none because the news
  feed has no politics stories (its categories are general, business, weather,
  technology, health and science). Refresh reloads the list.
- **News tabs:** Videos lists videos marked "In-app browser", and a France 24
  video opened in the in-app browser with a **Done** header; Broadcasts lists
  Al Jazeera English, France 24 English, DW News, BBC News, CGTN Live, WION
  and NDTV 24x7 with Watch live; X / OSINT lists the OSINT accounts.
- **Batman Mode:** starting from All screens, the empty screen shows Cases,
  Records and Saved, New case, Ask ThielBot, Search records, Web search and
  Reports. Creating a case opens the workspace with Add evidence, Ask
  ThielBot, the five tabs and a menu. Each tab renders: Evidence (empty
  prompt), Links ("Add at least two items before linking them."), Timeline
  ("None of these items carry a date."), Analysis (ThielBot question and Ask
  ThielBot, gated on two items) and Report (Report body, Save report, Share
  report). The menu shows Edit case, Share read-only link and Delete case;
  Delete asks to confirm and removes the case. The test case was deleted after
  the check.
- **Crime Data:** the National tab shows the snapshot figures and trends. In
  Cities, typing `Austin` lists Austin, Texas (Population 984,613, 466.9
  violent, Murder 6.6, Property 3,242) and the other Austin matches; tapping
  Austin, Texas opens its detail dialog with the rates and Close. In
  Offenders, the location button reads "Looking within 25 miles of you.",
  returns "3 results" with Registered offender rows and moves the map.
- **Earlier build:** PPN screen, in-app browser, News screen, Crime map and
  Offenders map were checked on earlier builds of the same debug APK.

Visual issue found, not fixed (visual changes wait for your OK): the News tab
row clips its labels. `Good Palantir News` shows as `Good` and `X / OSINT`
shows as `X /`.

Open note: the app showed a white screen once right after the debug reinstall
until it was closed and opened again. Watch for it on v0.4.

---

## 7. v0.6 work: auto update, the new bottom bar, the Firebase cache and the backlog

**Auto update (Android).** On launch the app asks GitHub for the latest release,
at most once a day and only on Wi-Fi; Settings also has a Check for updates
button. A newer release shows a card on Home with its notes and Download and
Later; Download fetches the APK with DownloadManager, a notification says when
it is ready, and tapping it opens the system installer (Android asks to allow
"install unknown apps" the first time). `GoodUpdates.kt` holds this, the
manifest adds `REQUEST_INSTALL_PACKAGES`, and the GitHub API allows 60 checks
an hour without a token, so one a day is well inside it.

**Bottom bar.** Up to four side tabs around a fixed raised All button (default
Home, Maps | All | News, Batman), drawn with real icons (`GoodIcons.kt`)
instead of text glyphs. The setup's Tabs page picks any four tabs and no
longer resets to the default when the flow is skipped or closed. The All
button opens the All screens grid on every native screen: the page behind goes
out of focus (a real window blur on Android 12 and up, a dark scrim on older
phones), then the cards spring out from the bottom with a 22 ms stagger, after
GoodAllScreensSheet.swift. Edit shows the iPhone's tools: arrows to reorder,
Bar to add or remove a tab on the bottom bar, Hide to keep an app out of the
grid.

**X Posts.** The News tab, the title map and the web registry now say X Posts
instead of X / OSINT, which clipped on the APK.

**API: 15 minute Firebase cache.** Every 15 minutes the API saves what the app
loads (the api-cache namespaces, the threat summary, MediaStack and keyword
tags) into one file, `cache/bundle.json`, in the Firebase Storage bucket,
replacing the old one. A restarted or woken instance reads that file first on
boot, then the hourly snapshot tarball as the backup, so it answers with real
data before any catch-up job runs. It is on only when the Render environment
has the service account:

| Render variable | Value |
| --- | --- |
| `FIREBASE_SERVICE_ACCOUNT` | the service-account JSON (raw or base64) |
| `FIREBASE_PROJECT_ID` | `good-palantir` (default) |
| `FIREBASE_STORAGE_BUCKET` | `good-palantir.firebasestorage.app` (default) |
| `CLOUD_CACHE` | `0` switches the cache and backlog off |
| `BACKLOG_KEEP_DAYS` | 90 (default) |
| `BACKLOG_HOUR_ET` | 15 (default, the 15:00 ET store) |
| `BOOT_SEED` | `0` skips the boot seed |

`GET /api/cache-status` reports whether Firebase is connected, the last bundle
size and the last backlog day saved (no secrets).

**API: daily backlog.** At the 15:00 ET store the API saves the day's desk
index (title, source, url, date, place, risk, tags, summary per record) to
`backlog/<day>.json` in Storage with a small Firestore row per day (day,
count, savedAt, bytes). Days older than 90 are deleted. The desk index merges
the whole backlog with today's build, so Batman Mode's record count and Search
records reach earlier days, and the app reads `/api/desk/index` (with the
backlog) before the snapshot's index file. The API route, the web's
discovery index and the native Batman list cap went up (900 to 3000 rows).

**API: load hardening.** The native News page tries the wire a second time
when a Render instance is still waking, then falls back to the collector's
published snapshot files on the CDN for news, X posts and videos, so the wire
answers even while Render is asleep. `firebase-admin` is in package.json and
the lock.
