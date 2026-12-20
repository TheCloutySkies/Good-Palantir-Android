# Good Palantir for Android

This is the official Android build and release repository for
[Good Palantir](https://github.com/TheCloutySkies/Good-Palantir).

- **Android APK releases:** https://github.com/TheCloutySkies/Good-Palantir-Android/releases
- **Upstream Good Palantir:** https://github.com/TheCloutySkies/Good-Palantir
- **Android project:** [`Documents/SuperMap/SuperMap/android`](Documents/SuperMap/SuperMap/android)
- **Release workflow:** [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml)
- **Android setup and signing guide:** [`Documents/SuperMap/SuperMap/PlayStore.md`](Documents/SuperMap/SuperMap/PlayStore.md)

## Releasing an APK

1. Push to `main` in this repository, or create a tag like `v1.0.0`.
2. Open **Actions → Android APK release → Run workflow** on GitHub.
   Set the workflow input `version` to the release tag you want (for example
   `v1.0.0`). Leave it blank to publish `v0.1.<run number>`.
3. The workflow builds the web bundle, syncs Capacitor, builds the APK on the
   GitHub runner, and attaches it to this repository's **Releases** page.

Pushing a tag such as `git tag v1.0.0 && git push origin v1.0.0` starts the
same workflow automatically.

### Signing and Google Sign-In secrets

Add these repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Purpose |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 of the release/upload keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias (`upload`) |
| `ANDROID_KEY_PASSWORD` | Key password |
| `GOOGLE_SERVICES_JSON` | Firebase Android `google-services.json` for native Google Sign-In |

Without the signing secrets the workflow publishes a debug-signed APK. Without
`GOOGLE_SERVICES_JSON`, email and anonymous accounts still work; Google sign-in
shows a configuration message. Full setup commands are in
[`PlayStore.md`](Documents/SuperMap/SuperMap/PlayStore.md).

## What lives here

This repository carries the full Good Palantir source plus the Android
Capacitor project and native Jetpack Compose screens. Native Android UI sits in
`android/app/src/main/java/org/cloutyskies/goodpalantir/native/` above the
Capacitor WebView; the WebView remains the React store, Firebase and API
runtime, matching how the iPhone keeps its WKWebView behind SwiftUI. Routes
whose Compose phase has not landed yet keep the web phone shell.

## Keeping in step with Good Palantir

Add the upstream repository once, then merge it into this fork and push:

```bash
git remote add upstream https://github.com/TheCloutySkies/Good-Palantir.git
git fetch upstream
git merge upstream/main
git push origin main
```

Android-only work belongs on this repository's `main`; upstream website,
iPhone and API work stays in the upstream repository.
