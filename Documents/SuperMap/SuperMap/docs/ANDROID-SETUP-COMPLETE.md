# Good Palantir Android: v0.4 setup and checks

What is done, what is left, and how to check each part. Do the sections in order.

---

## 1. Workers: secrets added, confirm the next run passes

The seven failing workers (Admin worker, ThreatFox enrichment, Person
investigation, SpiderFoot passive scan, URLhaus enrichment, OpenOSINT passive
scan, Firebase sweeper) failed on runs from 2026-12-21 02:23 to 02:40 UTC, which
were before the repository secrets were added to `Good-Palantir-Android`. Trigger
each worker once and read the new run:

```bash
for w in "Admin worker" "ThreatFox enrichment" "Person investigation" "SpiderFoot passive scan" "URLhaus enrichment" "OpenOSINT passive scan" "Firebase sweeper"; do
  gh workflow run "$w" --repo TheCloutySkies/Good-Palantir-Android
done
gh run list --repo TheCloutySkies/Good-Palantir-Android --limit 10
```

If `gh` is missing: `brew install gh` then `gh auth login`.

These are the secrets each workflow reads:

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

If a worker still fails, open its failing step in the run log and compare the
message with the secret it reads above. A wrong `FIREBASE_SERVICE_ACCOUNT` value
shows up as an invalid private key or a JSON parse error; a missing
`FIREBASE_STORAGE_BUCKET` shows up as a bucket lookup error.

The workflow action versions are already on `actions/checkout@v7` and
`actions/setup-node@v7` (Node 24 runtime); the Node 20 deprecation warning is
gone. The scripts themselves still run on Node 20.

---

## 2. Render API: set the Groq key and deploy the fixed API files

The live API at https://supermap-api.onrender.com still returns
`"method": "digest", "fallback": true` with the old "strongest development in
the current record" text. Two things are left.

### 2a. Copy the fixed API files to the upstream repository

Render builds the API from the upstream `Good-Palantir` repository. The two
fixed files are `threatSummary.js` and `llmClient.js`. If a clone named
`upstream-deploy` is in this project folder and its commit
"Sharper Threat Summary prompt, fallback and web sources" is already made, one
push finishes it:

```bash
cd /Users/cloutyskies/Good-Palantir-Android/upstream-deploy
git status
git push origin main
```

If you clone upstream yourself instead, copy the two files and commit them:

```bash
UPSTREAM="$HOME/Good-Palantir"
ANDROID="$HOME/Good-Palantir-Android"

cp "$ANDROID/Documents/SuperMap/situational-awareness-api/services/threatSummary.js" \
   "$UPSTREAM/Documents/SuperMap/situational-awareness-api/services/threatSummary.js"
cp "$ANDROID/Documents/SuperMap/situational-awareness-api/services/llmClient.js" \
   "$UPSTREAM/Documents/SuperMap/situational-awareness-api/services/llmClient.js"

cd "$UPSTREAM"
git add Documents/SuperMap/situational-awareness-api/services/threatSummary.js \
        Documents/SuperMap/situational-awareness-api/services/llmClient.js
git commit -m "Sharper Threat Summary prompt, fallback and web sources"
git push
```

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

The commit with all the Android work is on `main`, and the release is started by
pushing a `release/v*` branch (the same trigger that built `v0.3`):

```bash
cd /Users/cloutyskies/Good-Palantir-Android
git switch -c release/v0.4
git push -u origin release/v0.4
git switch main
```

Or use the Actions button:
https://github.com/TheCloutySkies/Good-Palantir-Android/actions/workflows/android-release.yml
then **Run workflow** with version `v0.4`.

Watch the run:
https://github.com/TheCloutySkies/Good-Palantir-Android/actions/workflows/android-release.yml

When it is green, the release page has the APKs:
https://github.com/TheCloutySkies/Good-Palantir-Android/releases
(good-palantir-0.4-android.apk and good-palantir-0.4-wear.apk).

Install on the phone: tap `good-palantir-0.4-android.apk`, allow your browser to
install unknown apps, then tap **Install**. Upgrading over `v0.3` works because
the release signing key is in the repository secrets.

If the workflow fails and you need a local APK right now:

```bash
cd /Users/cloutyskies/Good-Palantir-Android/Documents/SuperMap/SuperMap
npm ci
npm run build:android
npx cap sync android
cd android
./gradlew :app:assembleDebug
```

The local debug APK is at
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
10. The next APK release (v0.5) picks it up automatically: the workflow writes
    `android/app/google-services.json`, Gradle applies
    `com.google.gms.google-services`, and the release notes say
    `Google Sign-In: packaged with Firebase`.

No app code change is needed. The button already calls the native
`@capacitor-firebase/authentication` Google sign-in.

---

## 5. What to check in the new APK

- **Setup saves:** reinstall or clear app data, run setup again, hide all but
  two dashboard cards. Home shows only those two.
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

Checked on the Pixel emulator with the debug build:

- Center on me in Maps: after a mock location in Austin, the map moves from the
  world view to Austin at street zoom.
- Flock mode: the camera count reads 5 at street zoom and 449 zoomed out;
  cluster bubbles show their counts (2 to 127 in the Texas view); the two
  single cameras in that view draw their blue direction cones. A fix was made
  during this pass: the cone source was never filled, because the feature push
  used the wrong source id. It now fills `good-cones`.
- Map sheet: map mode rows, base map grid, layers and saved areas all render
  and the Flock row switches the mode.
- PPN screen, in-app browser, News screen, Crime map and Offenders map were
  checked on earlier builds of the same debug APK.

Not checked yet on the emulator:

- Batman Mode tabs and its header menu on the new workspace.
- News search, topic filters, videos and broadcasts against a warm API.
- Crime city card details and the offender location button.
- The last build shows a white screen after reinstall until the app is closed
  and opened again. It was not seen on the build before the cone fix; check it
  on v0.4.
