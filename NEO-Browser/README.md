# NEO Browser

A Kotlin-first Android browser built on the Android System WebView (Chromium-based).

## Included
- Address bar with URL and search handling
- Back, forward, reload and home controls
- Multiple in-app tabs
- Bookmarks and browsing history
- Private tabs (separate no-cookie/no-cache configuration)
- Web file chooser and DownloadManager downloads
- Dark, restrained glass-inspired navigation styling
- External handling for non-HTTP(S) schemes

## Build
Open this folder in Android Studio with JDK 17 and Android SDK 35 installed, then sync Gradle and run `:app:assembleDebug`.

Or from a machine with Android SDK / Gradle configured:
```bash
gradle :app:assembleDebug
```

## Important limitations
This is a functional starter browser project, not a full Chromium fork. It uses the Android WebView installed on the device. Private mode is a best-effort isolated mode, not a forensic privacy guarantee; Android WebView cookie/cache behavior can be process-global. Tabs are UI-level WebView instances and should be further hardened before production. No account sync, password manager, extension system, full filter-list ad blocker, or background media service is included. This project has not been compiled or device-tested in this environment.

NEO is independent of the Naseem app and uses application ID `com.neo.browser`.
