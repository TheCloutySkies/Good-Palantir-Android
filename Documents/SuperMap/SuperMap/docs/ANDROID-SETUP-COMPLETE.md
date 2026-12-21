# Good Palantir Android: v0.4 status and checks

What is done, what is still open, and how to check each part. Do the open
sections in order.

---

## 1. Workers: secrets added, the new runs still fail

You added the repository secrets to `Good-Palantir-Android`. The push of `main`
(`dd2b535`) ran the path-triggered workers once more at 2026-12-21 07:36 UTC,
and they still failed:

| Run | Failing step |
| --- | --- |
| Firebase sweeper | Sweep expired media, album photos and drops |
| Firebase storage audit | step log needs sign-in |
| ThreatFox enrichment | Run the queued ThreatFox lookups |
| URLhaus enrichment | step log needs sign-in |
| Person investigation | Run the queued person lookups |
| OpenOSINT passive scan | step log needs sign-in |

The workflow logs need a GitHub sign-in (the GitHub API says "Must have admin
rights to Repository." for anonymous requests). Open one of the runs signed in
and read the failing step:

https://github.com/TheCloutySkies/Good-Palantir-Android/actions/runs/50752621795/job/156612777876

Open the **Annotations** panel to see the failed step quickly, then expand its
log. These are the secrets each workflow reads:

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

The failing steps exit with code 1 in about a second, which is where the
scripts check their settings first. The error line in the log names the
problem (a missing variable, invalid JSON, or a private key error). Trigger
each worker again after fixing:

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

## 3. v0.4 release

The release is published:
https://github.com/TheCloutySkies/Good-Palantir-Android/releases/tag/v0.4

| Asset | Size |
| --- | --- |
| `good-palantir-0.4-android.apk` | 63.4 MB |
| `good-palantir-0.4-wear.apk` | 5.0 MB |

The release notes say **Signing: release key from repository secrets**, so the
Android signing secrets are working. Google Sign-In is not in this build
(`Google Sign-In: not configured in this build; email and anonymous accounts
work`); it comes after section 4 in the next release.

Install on the phone: tap `good-palantir-0.4-android.apk`, allow your browser
to install unknown apps, then tap **Install**. Upgrading over `v0.3` works
because the release signing key is in the repository secrets.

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

## 4. Google Sign-In (after v0.4 is installed)

1. Open https://console.firebase.google.com/project/good-palantir/settings/general
2. Scroll to **Your apps**, click **Add app** then **Android**.
3. Android package name: `org.cloutyskies.goodpalantir`
4. App nickname: `Good Palantir Android`
5. Get the fingerprints on this Mac:

```bash
# Release/upload key (the same keystore used by the APK workflow)
keytool -list -v -keystore /path/to/upload-keystore.jks -alias upload

# Debug key on this Mac (optional, for local debug builds)
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
```

6. Copy the **SHA-1** (and **SHA-256**) from both outputs into the Firebase
   Android app, then click **Save**.
7. Download `google-services.json` from Firebase to `~/Downloads/google-services.json`.
8. Add it as the repository secret:

```bash
cd /Users/cloutyskies/Good-Palantir-Android
gh secret set GOOGLE_SERVICES_JSON --repo TheCloutySkies/Good-Palantir-Android < <(base64 -i ~/Downloads/google-services.json)
```

9. In Firebase console, **Authentication** then **Sign-in method**, enable
   **Google** and choose a support email.
10. The next APK release picks it up automatically: the workflow writes
    `android/app/google-services.json`, Gradle applies
    `com.google.gms.google-services`, and the release notes say
    `Google Sign-In: packaged with Firebase`.

No app code change is needed. The button already calls the native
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
