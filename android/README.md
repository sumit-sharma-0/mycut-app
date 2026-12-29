# MyCut Android (test app)

Single-Activity native WebView wrapper around the MyCut web editor.
No Capacitor/Gradle: manual lightweight build (aapt2 + javac + d8 + apksigner).

- Package: `com.sumit.mycut`, version `1.1-test` (code 2), minSdk 29, target/compile SDK 35
- Editor: `app/src/main/assets/www/index.html` (exported from the MyCut space,
  plus one injected download-bridge script — see `tools/bridge.js`)
- Served in-app as `https://appassets.androidplatform.net/assets/www/index.html`
  so IndexedDB/localStorage, mic (getUserMedia) and GitHub CORS fetches work.
- Store assets stay online on GitHub; downloads cache in IndexedDB.
- File picker via Storage Access Framework (video/image/audio, multiple).
- Exports (blob downloads) are intercepted and saved via MediaStore:
  video -> Movies/MyCut, image -> Pictures/MyCut, audio -> Music/MyCut,
  other -> Download/MyCut.
- Permissions: INTERNET, RECORD_AUDIO (voiceover), CAMERA (capture inputs).
  No broad storage permission.

## Rebuild

Toolchain expected at `~/workspace/android-toolchain`
(JDK 17 in `jdk17/`, `sdk/platforms/android-35`, `sdk/build-tools/35.0.0`,
debug keystore `debug.keystore`).

```bash
./build.sh   # -> build/MyCut-test.apk (debug signed)
```

`tools/prepare_assets.py` re-copies the exported editor HTML and injects the
bridge; `tools/make_icons.py` regenerates launcher icons.

## Not yet verified (needs the Redmi phone)

Install/launch, WebView MP4/WebCodecs + MediaRecorder export, export save to
gallery, file picker with real videos, GitHub store load/download, AI cutout
model download, voiceover mic. This is a debug-signed test APK, not a Play
Store release (that needs a signed AAB + Play Console).
