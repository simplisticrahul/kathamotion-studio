# KathaMotion Studio — Native Android App

Native Kotlin + Android WebView wrapper for **KathaMotion Studio** (`com.kathamotion.studio`, Android 7.0–15+, `minSdk 24`, `targetSdk 35`).

## Native Integrations Built In
- **Secure HTTPS Origin (`WebViewAssetLoader`)** — Serves `assets/index.html` over `https://appassets.androidplatform.net/assets/index.html` so `IndexedDB`, `localStorage`, `getUserMedia`, `MediaRecorder`, `canvas.captureStream()`, and `Clipboard` all run cleanly offline without `file://` restrictions.
- **Chunked Native Downloads Bridge (`KathaAndroid`)** — Intercepts `<a download>` (`blob:` / `data:`) exports in 192 KB chunks (avoiding Android Binder limits for large MP4/WebM videos) and saves directly to **`Downloads/KathaMotion/`** via `MediaStore` (API 29+) or public Downloads (API 24–28).
- **Native File Picker** — Full `onShowFileChooser` support for importing `.json`, MP3/WAV voiceovers, background images, PNG props, and watermarks.
- **Runtime Microphone Permission** — Handles `RECORD_AUDIO` permission prompts cleanly for per-shot voiceover recording.
- **Native Clipboard & TTS Bridge** — Reliable `ClipboardManager` copying for prompts/JSON and `TextToSpeech` helper methods.
- **Fullscreen, Dark System Bars & Smart Back Button** — Hardware back exits fullscreen first, closes open modals next, then asks for a second press to exit.
- **Adaptive Launcher Icon** — Vector amber play icon on dark `#090c12` background.

## Sync Web App & Rebuild Locally
```bash
# After editing ../index.html:
./sync-assets.sh

# Build debug APK (requires JDK 17/21, Gradle 8.x, Android SDK 35):
gradle assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
