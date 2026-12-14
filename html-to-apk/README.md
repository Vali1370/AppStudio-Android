# HTML to APK Converter

Standalone Android app prototype. Imports one HTML file or a ZIP with an index HTML and local assets, previews it, injects it into a bundled WebView shell, and attempts to sign the resulting APK locally with Android Keystore and apksig.

## Current scope
- Offline HTML/HTM and ZIP import.
- ZIP path traversal, duplicate entry, and expanded-size checks.
- Local WebView preview.
- Local APK assembly and on-device signing implementation.
- No Firebase, cloud sync, or cloud build.

## Known limitations before calling this production-ready
The generated app currently has a fixed package ID (com.htmltoapk.generated), launcher label (HTML Web App), and version (1.0). Repeated exports replace the same installed app. Custom package IDs, launcher icon, editable launcher label/version, APK alignment, Android 14 on-device signing and installation verification are not yet proven. The APK produced by CI is the converter app itself, not an HTML-derived app.

## CI
Run with JDK 17 and Android SDK 35: gradle :app:testDebugUnitTest :app:assembleDebug
